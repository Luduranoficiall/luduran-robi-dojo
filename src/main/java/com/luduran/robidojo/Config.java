package com.luduran.robidojo;

import java.util.Map;

/**
 * Configuração só por variável de ambiente. Nenhuma chave em código, em arquivo
 * do repositório ou em URL. Sem as variáveis, Meta e Gemini ficam desligados e
 * o programa roda só a demonstração local.
 */
public record Config(int porta, String arquivoEstado, String geminiApiKey, String geminiModelo,
        boolean geminiLigado, String whatsappAppSecret, String whatsappAccessToken,
        String whatsappPhoneNumberId, String metaVerifyToken, String professorWhatsapp) {

    public static Config fromEnv() { return from(System.getenv()); }
    public static Config from(Map<String,String> e) {
        return new Config(
            inteiro(e.getOrDefault("PORT", "8080"), 8080),
            e.getOrDefault("ROBI_DOJO_STATE_FILE", "data/robi-dojo.json"),
            v(e, "GEMINI_API_KEY"), e.getOrDefault("GEMINI_MODEL", "gemini-2.5-flash"),
            "true".equalsIgnoreCase(e.getOrDefault("ROBI_DOJO_GEMINI_ENABLED", "false")),
            v(e, "WHATSAPP_APP_SECRET"), v(e, "WHATSAPP_ACCESS_TOKEN"),
            v(e, "WHATSAPP_PHONE_NUMBER_ID"), v(e, "META_VERIFY_TOKEN"),
            v(e, "PROFESSOR_WHATSAPP"));
    }
    private static String v(Map<String,String> e, String k) { String s = e.get(k); return s == null ? "" : s.trim(); }
    private static int inteiro(String s, int padrao) { try { return Integer.parseInt(s.trim()); } catch (Exception x) { return padrao; } }

    public boolean whatsappPronto() {
        return !whatsappAppSecret.isBlank() && !whatsappAccessToken.isBlank()
            && !whatsappPhoneNumberId.isBlank() && !metaVerifyToken.isBlank();
    }
    public boolean geminiPronto() { return geminiLigado && !geminiApiKey.isBlank(); }
    /** Resumo seguro para log e tela: diz o que está ligado, nunca o valor. */
    public String resumoSeguro() {
        return "WhatsApp Meta: " + (whatsappPronto() ? "configurado" : "desligado, faltam variáveis de ambiente")
             + ". Gemini opcional: " + (geminiPronto() ? "ligado" : "desligado") + ".";
    }
}
