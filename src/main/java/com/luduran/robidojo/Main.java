package com.luduran.robidojo;

import com.sun.net.httpserver.*;
import java.io.IOException;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.time.*;
import java.util.*;
import java.util.concurrent.Executors;

/**
 * Servidor Java puro, sem framework. Sobe sempre a demonstração local. O webhook
 * da Meta só processa alguma coisa com todas as variáveis de ambiente presentes
 * e assinatura HMAC válida. Sem isso, falha fechada.
 */
public final class Main {
    private final Config cfg;
    private final FlowEngine engine;
    private final Clients.WhatsAppClient whatsapp;
    private final Clients.NotifyOwner notify;
    private final Guards.DedupGuard dedup = new Guards.DedupGuard(Duration.ofHours(24));
    private final Guards.RateLimiter limite = new Guards.RateLimiter(120);

    Main(Config cfg) {
        this.cfg = cfg;
        KnowledgeBase kb = KnowledgeBase.dojoDemonstracao();
        ConversationStore store = new ConversationStore(Path.of(cfg.arquivoEstado()));
        Clients.GeminiClient gemini = new Clients.GeminiClient(cfg, kb);
        this.engine = new FlowEngine(kb, store,
                gemini.enabled() ? gemini::answerFromBase : null, Duration.ofHours(12));
        this.whatsapp = new Clients.WhatsAppClient(cfg);
        this.notify = new Clients.NotifyOwner(cfg, whatsapp);
    }

    public static void main(String[] args) throws Exception {
        Config cfg = Config.fromEnv();
        Main app = new Main(cfg);
        HttpServer server = HttpServer.create(new InetSocketAddress(cfg.porta()), 0);
        server.createContext("/", app::rota);
        server.setExecutor(Executors.newFixedThreadPool(4));
        server.start();
        System.out.println("Robi Dojo no ar na porta " + cfg.porta() + ". Demonstração local em / . " + cfg.resumoSeguro());
    }

    private void rota(HttpExchange x) throws IOException {
        try {
            String path = x.getRequestURI().getPath();
            String method = x.getRequestMethod();
            if (path.equals("/") && method.equals("GET")) { send(x, 200, "text/html; charset=utf-8", DemoPage.HTML); return; }
            if (path.equals("/health") && method.equals("GET")) {
                sendJson(x, 200, Map.of("status", "ok", "whatsapp", cfg.whatsappPronto() ? "configurado" : "desligado",
                        "gemini", cfg.geminiPronto() ? "ligado" : "desligado", "demo", "dados fictícios")); return;
            }
            if (path.equals("/api/demo/chat") && method.equals("POST")) { demoChat(x); return; }
            if (path.equals("/api/demo/reset") && method.equals("POST")) {
                Map<String,Object> b = Json.object(body(x));
                engine.store().reset(idSeguro(Json.str(b, "conversationId")));
                sendJson(x, 200, Map.of("ok", true)); return;
            }
            if (path.equals("/webhook") && method.equals("GET")) { verificarWebhook(x); return; }
            if (path.equals("/webhook") && method.equals("POST")) { receberWebhook(x); return; }
            sendJson(x, 404, Map.of("erro", "rota não encontrada"));
        } catch (IllegalArgumentException e) {
            sendJson(x, 400, Map.of("erro", "pedido inválido"));
        } catch (Exception e) {
            System.err.println("Erro interno: " + e.getMessage());
            sendJson(x, 500, Map.of("erro", "erro interno"));
        }
    }

    private void demoChat(HttpExchange x) throws IOException {
        Map<String,Object> b = Json.object(body(x));
        String id = idSeguro(Json.str(b, "conversationId"));
        String mensagem = Json.str(b, "message");
        if (mensagem.length() > 1000) { sendJson(x, 413, Map.of("erro", "mensagem longa demais")); return; }
        Instant agora = Instant.now();
        if (!limite.allow(id, agora.atZone(FlowEngine.FUSO).toLocalDate().toString())) {
            sendJson(x, 429, Map.of("erro", "teto diário da demonstração atingido")); return;
        }
        String reply = engine.handle(id, mensagem, agora);
        List<Object> avisos = new ArrayList<>();
        engine.store().avisos.stream().filter(a -> a.conversa().equals(id))
            .forEach(a -> avisos.add(Map.of("tipo", a.tipo(), "resumo", a.resumo(), "quando", a.quando())));
        List<Object> programados = new ArrayList<>();
        engine.store().programados.stream().filter(p -> p.conversa().equals(id))
            .forEach(p -> programados.add(Map.of("tipo", p.tipo(), "quando", p.quando(), "texto", p.texto())));
        Map<String,Object> out = new LinkedHashMap<>();
        out.put("reply", reply); out.put("paused", reply.isBlank());
        out.put("state", engine.store().get(id).state.name());
        out.put("avisos", avisos); out.put("programados", programados);
        out.put("demo", true);
        sendJson(x, 200, out);
    }

    private void verificarWebhook(HttpExchange x) throws IOException {
        Map<String,String> q = query(x.getRequestURI().getRawQuery());
        if (cfg.metaVerifyToken().isBlank()) { send(x, 503, "text/plain", "webhook desligado"); return; }
        if ("subscribe".equals(q.get("hub.mode")) && cfg.metaVerifyToken().equals(q.get("hub.verify_token"))) {
            send(x, 200, "text/plain", q.getOrDefault("hub.challenge", "")); return;
        }
        send(x, 403, "text/plain", "recusado");
    }

    private void receberWebhook(HttpExchange x) throws Exception {
        byte[] bytes = x.getRequestBody().readNBytes(256 * 1024);
        if (!cfg.whatsappPronto()) { sendJson(x, 503, Map.of("erro", "integração Meta desligada, faltam variáveis de ambiente")); return; }
        String assinatura = x.getRequestHeaders().getFirst("X-Hub-Signature-256");
        if (!Guards.HmacVerifier.valid(cfg.whatsappAppSecret(), bytes, assinatura)) {
            sendJson(x, 401, Map.of("erro", "assinatura inválida")); return;
        }
        Map<String,Object> root = Json.object(new String(bytes, StandardCharsets.UTF_8));
        int antes = engine.store().avisos.size();
        for (Object entry : Json.listOf(root.get("entry")))
          for (Object change : Json.listOf(Json.mapOf(entry).get("changes")))
            for (Object msg : Json.listOf(Json.mapOf(Json.mapOf(change).get("value")).get("messages"))) {
                Map<String,Object> m = Json.mapOf(msg);
                String idMensagem = Json.str(m, "id");
                if (!dedup.firstTime(idMensagem, Instant.now())) continue;
                if (!"text".equals(Json.str(m, "type"))) continue;
                String de = Json.str(m, "from");
                String texto = Json.str(Json.mapOf(m.get("text")), "body");
                if (de.isBlank() || texto.isBlank()) continue;
                if (!limite.allow(de, LocalDate.now(FlowEngine.FUSO).toString())) continue;
                String resposta = engine.handle(de, texto, Instant.now());
                if (!resposta.isBlank()) whatsapp.sendText(de, resposta);
            }
        for (int i = antes; i < engine.store().avisos.size(); i++) notify.notify(engine.store().avisos.get(i));
        sendJson(x, 200, Map.of("ok", true));
    }

    private static String idSeguro(String id) {
        String s = id == null ? "" : id.replaceAll("[^A-Za-z0-9_-]", "");
        return s.isBlank() ? "demo-anonimo" : s.substring(0, Math.min(64, s.length()));
    }
    private static Map<String,String> query(String raw) {
        Map<String,String> q = new HashMap<>();
        if (raw == null) return q;
        for (String par : raw.split("&")) {
            String[] p = par.split("=", 2);
            q.put(URLDecoder.decode(p[0], StandardCharsets.UTF_8),
                  p.length > 1 ? URLDecoder.decode(p[1], StandardCharsets.UTF_8) : "");
        }
        return q;
    }
    private static String body(HttpExchange x) throws IOException {
        return new String(x.getRequestBody().readNBytes(64 * 1024), StandardCharsets.UTF_8);
    }
    private static void sendJson(HttpExchange x, int status, Object valor) throws IOException {
        send(x, status, "application/json; charset=utf-8", Json.write(valor));
    }
    private static void send(HttpExchange x, int status, String tipo, String texto) throws IOException {
        byte[] b = texto.getBytes(StandardCharsets.UTF_8);
        x.getResponseHeaders().set("Content-Type", tipo);
        x.getResponseHeaders().set("X-Content-Type-Options", "nosniff");
        x.sendResponseHeaders(status, b.length);
        x.getResponseBody().write(b);
        x.close();
    }
}
