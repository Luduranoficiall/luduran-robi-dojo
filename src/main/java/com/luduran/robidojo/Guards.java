package com.luduran.robidojo;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Duration;
import java.time.Instant;
import java.util.*;
import java.util.regex.*;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

public final class Guards {
    private Guards() {}

    /** Assinatura do webhook da Meta. Falha fechada: sem segredo ou sem assinatura válida, recusa. */
    public static final class HmacVerifier {
        public static boolean valid(String secret, byte[] body, String header) {
            if (secret == null || secret.isBlank() || body == null || header == null
                    || !header.startsWith("sha256=")) return false;
            try {
                Mac mac = Mac.getInstance("HmacSHA256");
                mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
                String expected = "sha256=" + HexFormat.of().formatHex(mac.doFinal(body));
                return MessageDigest.isEqual(expected.getBytes(StandardCharsets.UTF_8),
                        header.trim().getBytes(StandardCharsets.UTF_8));
            } catch (Exception e) { return false; }
        }
        public static String sign(String secret, byte[] body) {
            try {
                Mac mac = Mac.getInstance("HmacSHA256");
                mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
                return "sha256=" + HexFormat.of().formatHex(mac.doFinal(body));
            } catch (Exception e) { throw new IllegalStateException(e); }
        }
    }

    /** A Meta reenvia eventos. O mesmo ID de mensagem só é processado uma vez na janela. */
    public static final class DedupGuard {
        private final Duration janela;
        private final Map<String,Instant> vistos = new LinkedHashMap<>();
        public DedupGuard(Duration janela) { this.janela = janela; }
        public synchronized boolean firstTime(String id, Instant agora) {
            if (id == null || id.isBlank()) return false;
            vistos.entrySet().removeIf(e -> e.getValue().plus(janela).isBefore(agora));
            if (vistos.containsKey(id)) return false;
            vistos.put(id, agora); return true;
        }
    }

    /**
     * Trava de saída. Preço ou horário que não esteja na base da academia não
     * sai, venha do fluxo ou do modelo de IA opcional. No lugar, vai a resposta
     * segura de confirmar com o professor.
     */
    public static final class OutputGuard {
        private static final Pattern PRECO = Pattern.compile("R\\$\\s*([0-9][0-9.]*(?:,[0-9]{2})?)");
        private static final Pattern HORA = Pattern.compile("\\b([0-9]{1,2})h([0-9]{2})?\\b");
        private final KnowledgeBase kb;
        public OutputGuard(KnowledgeBase kb) { this.kb = kb; }

        public boolean ok(String texto) {
            Set<String> precos = new HashSet<>();
            Matcher base = PRECO.matcher(kb.contexto());
            while (base.find()) precos.add(base.group(1));
            Matcher p = PRECO.matcher(texto);
            while (p.find()) if (!precos.contains(p.group(1))) return false;
            Set<String> horas = new HashSet<>();
            kb.turmas().forEach(t -> horas.add(t.hora().getHour() + "h"
                    + String.format("%02d", t.hora().getMinute())));
            horas.add(kb.humanoInicio() + "h"); horas.add(kb.humanoFim() + "h");
            Matcher h = HORA.matcher(texto);
            while (h.find()) {
                String v = h.group(2) == null ? h.group(1) + "h" : h.group(1) + "h" + h.group(2);
                boolean aceita = horas.contains(v)
                        || (h.group(2) == null && horas.stream().anyMatch(x -> x.startsWith(v)));
                if (!aceita) return false;
            }
            String t = texto.toLowerCase(Locale.ROOT);
            return !t.contains("garantido") && !t.contains("desconto especial");
        }
        public String apply(String texto) {
            return ok(texto) ? texto
                : "Essa informação eu não tenho confirmada na base da academia. Vou confirmar com o professor e ele te responde no horário de atendimento, das "
                  + kb.humanoInicio() + "h às " + kb.humanoFim() + "h.";
        }
    }

    /** Teto simples de mensagens por conversa por dia, para proteger número e custo. */
    public static final class RateLimiter {
        private final int teto; private final Map<String,Integer> conta = new HashMap<>();
        public RateLimiter(int teto) { this.teto = teto; }
        public synchronized boolean allow(String conversa, String dia) {
            String k = conversa + "|" + dia;
            int n = conta.getOrDefault(k, 0);
            if (n >= teto) return false;
            conta.put(k, n + 1); return true;
        }
    }
}
