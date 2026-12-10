package com.luduran.robidojo;

import java.net.URI;
import java.net.http.*;
import java.time.Duration;
import java.util.*;

/**
 * Integrações externas prontas no código e desligadas sem variável de ambiente.
 * Nada aqui finge produção: sem chave, o método recusa ou devolve vazio.
 */
public final class Clients {
    private Clients() {}
    private static final HttpClient HTTP = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(10)).build();

    /** WhatsApp Cloud API oficial da Meta. Uma mensagem de texto completa por turno. */
    public static final class WhatsAppClient {
        private final Config cfg;
        public WhatsAppClient(Config cfg) { this.cfg = cfg; }
        public boolean enabled() { return cfg.whatsappPronto(); }
        public void sendText(String para, String texto) throws Exception {
            if (!enabled()) throw new IllegalStateException("WhatsApp desligado: faltam variáveis de ambiente da Meta.");
            if (texto == null || texto.isBlank()) return; // pausa de handoff não envia nada
            String body = Json.write(Map.of("messaging_product", "whatsapp", "to", para,
                    "type", "text", "text", Map.of("body", texto)));
            HttpRequest req = HttpRequest.newBuilder()
                .uri(URI.create("https://graph.facebook.com/v21.0/" + cfg.whatsappPhoneNumberId() + "/messages"))
                .timeout(Duration.ofSeconds(20))
                .header("Authorization", "Bearer " + cfg.whatsappAccessToken())
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(body)).build();
            HttpResponse<String> r = HTTP.send(req, HttpResponse.BodyHandlers.ofString());
            if (r.statusCode() / 100 != 2)
                throw new IllegalStateException("Meta recusou o envio com HTTP " + r.statusCode() + ".");
        }
    }

    /**
     * Gemini opcional para pergunta livre, sempre preso à base. A chave vai no
     * header x-goog-api-key, nunca na URL. Timeout, fallback vazio e OutputGuard
     * depois, no motor. Desligado por padrão, mesmo com chave presente.
     */
    public static final class GeminiClient {
        private final Config cfg; private final KnowledgeBase kb;
        public GeminiClient(Config cfg, KnowledgeBase kb) { this.cfg = cfg; this.kb = kb; }
        public boolean enabled() { return cfg.geminiPronto(); }
        public Optional<String> answerFromBase(String pergunta) {
            if (!enabled()) return Optional.empty();
            String prompt = "Você é o assistente virtual de uma academia de luta. Responda em português, "
                + "em uma mensagem só, usando apenas a base abaixo. Se a base não tiver a resposta, "
                + "responda exatamente: SEM_BASE. Nunca invente preço, horário, desconto ou promessa.\n\nBASE:\n"
                + kb.contexto() + "\n\nPERGUNTA: " + pergunta;
            try {
                String body = Json.write(Map.of("contents",
                        List.of(Map.of("parts", List.of(Map.of("text", prompt))))));
                HttpRequest req = HttpRequest.newBuilder()
                    .uri(URI.create("https://generativelanguage.googleapis.com/v1beta/models/"
                            + cfg.geminiModelo() + ":generateContent"))
                    .timeout(Duration.ofSeconds(20))
                    .header("x-goog-api-key", cfg.geminiApiKey())
                    .header("Content-Type", "application/json")
                    .POST(HttpRequest.BodyPublishers.ofString(body)).build();
                HttpResponse<String> r = HTTP.send(req, HttpResponse.BodyHandlers.ofString());
                if (r.statusCode() / 100 != 2) return Optional.empty();
                Map<String,Object> root = Json.object(r.body());
                List<Object> cand = Json.listOf(root.get("candidates"));
                if (cand.isEmpty()) return Optional.empty();
                List<Object> parts = Json.listOf(Json.mapOf(Json.mapOf(cand.get(0)).get("content")).get("parts"));
                if (parts.isEmpty()) return Optional.empty();
                String texto = Json.str(Json.mapOf(parts.get(0)), "text").trim();
                return texto.isBlank() || texto.equals("SEM_BASE") ? Optional.empty() : Optional.of(texto);
            } catch (Exception e) {
                return Optional.empty(); // fallback seguro: o fluxo determinístico responde
            }
        }
    }

    /** Avisos ao professor. Na demonstração ficam no registro e na tela. Em produção, WhatsApp dele. */
    public static final class NotifyOwner {
        private final Config cfg; private final WhatsAppClient whatsapp;
        public NotifyOwner(Config cfg, WhatsAppClient whatsapp) { this.cfg = cfg; this.whatsapp = whatsapp; }
        public void notify(Domain.Notice aviso) {
            if (!whatsapp.enabled() || cfg.professorWhatsapp().isBlank()) return;
            try { whatsapp.sendText(cfg.professorWhatsapp(), "Robi Dojo, " + aviso.tipo() + ": " + aviso.resumo()); }
            catch (Exception e) { System.err.println("Aviso ao professor não enviado: " + e.getMessage()); }
        }
    }
}
