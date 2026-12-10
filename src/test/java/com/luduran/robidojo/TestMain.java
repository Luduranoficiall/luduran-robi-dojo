package com.luduran.robidojo;

import com.luduran.robidojo.Domain.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.time.*;
import java.util.*;

/** Bateria de cenários sem framework. Sai com código diferente de zero se algo falhar. */
public final class TestMain {
    static int total = 0;
    static final ZonedDateTime DIA = ZonedDateTime.of(2026, 12, 10, 10, 0, 0, 0, FlowEngine.FUSO);
    static final Instant AGORA = DIA.toInstant();

    public static void main(String[] args) throws Exception {
        KnowledgeBase kb = KnowledgeBase.dojoDemonstracao();
        ConversationStore store = ConversationStore.emMemoria();
        FlowEngine e = new FlowEngine(kb, store);
        Scheduler s = new Scheduler(e);

        // 1. Preço da base
        String preco = e.handle("preco", "quanto custa?", AGORA);
        ok("preço da base", preco.contains("R$ 179") && preco.contains("R$ 229") && preco.contains("R$ 379") && preco.contains("R$ 50"));

        // 2. Horário real da grade
        String horario = e.handle("horario", "quais os horários de jiu-jitsu?", AGORA);
        ok("horário da grade", horario.contains("19h00") && horario.contains("7h00") && horario.contains("18h00") && !horario.contains("muay"));

        // 3. Fora da base, sem inventar e com aviso ao professor
        String sauna = e.handle("sauna", "vocês têm sauna?", AGORA);
        ok("fora da base não inventa", sauna.contains("não tenho cadastrado") && sauna.contains("avisei o professor"));
        ok("fora da base gera aviso", store.avisos.stream().anyMatch(a -> a.tipo().equals("FORA_DA_BASE") && a.conversa().equals("sauna")));

        // 4. Handoff por assunto fora da base, com pausa
        String h = e.handle("parceria", "quero falar de parceria com a academia", AGORA);
        ok("handoff de parceria", h.contains("chamei o professor") && store.get("parceria").state == State.HANDOFF);
        ok("pausa do handoff não responde", e.handle("parceria", "oi?", AGORA.plusSeconds(60)).isBlank());

        // Fluxo completo adulto até agendar
        String fim = agendarAdulto(e, "adulto", "Carlos Silva");
        ok("agendamento adulto completo", fim.contains("Aula experimental agendada") && fim.contains("Carlos Silva")
                && fim.contains("15 minutos antes") && fim.contains("endereço fictício"));
        ok("lembretes programados", store.programados.stream().filter(p -> p.conversa().equals("adulto")).count() == 2);
        ok("aviso de agendamento ao professor", store.avisos.stream().anyMatch(a -> a.tipo().equals("AGENDAMENTO") && a.conversa().equals("adulto")));

        // 5. Remarcação
        agendarAdulto(e, "remarca", "João Prado");
        String rem = e.handle("remarca", "não vou conseguir, quero remarcar", AGORA);
        ok("remarcação oferece novos horários", rem.contains("cancelei aquele horário") && rem.contains("1."));
        ok("agendamento antigo marcado como remarcado", store.agendamentos.stream()
                .anyMatch(b -> b.conversa.equals("remarca") && b.status.equals("REMARCADO")));

        // 6. Falta
        agendarAdulto(e, "falta", "Pedro Lima");
        String falta = s.followUp("falta", Scheduler.Tipo.FALTA, AGORA).orElse("");
        ok("follow-up de falta", falta.contains("Sentimos a sua falta") && falta.contains("novo horário"));
        ok("falta registrada", store.agendamentos.stream().anyMatch(b -> b.conversa.equals("falta") && b.status.equals("FALTOU")));

        // 7. Pós-experimental
        agendarAdulto(e, "pos", "Lucas Prado");
        String pos = s.followUp("pos", Scheduler.Tipo.POS_EXPERIMENTAL, AGORA).orElse("");
        ok("pós-experimental com planos da base", pos.contains("Como foi a aula experimental") && pos.contains("R$ 229"));

        // 8. Criança com responsável
        e.handle("crianca", "oi, queria jiu-jitsu", AGORA);
        e.handle("crianca", "é para minha filha, criança", AGORA);
        e.handle("crianca", "vai começar do zero", AGORA);
        String opcoes = e.handle("crianca", "noite", AGORA);
        ok("turma infantil oferecida", opcoes.contains("infantil") && opcoes.contains("18h00"));
        e.handle("crianca", "1", AGORA);
        String pedeResp = e.handle("crianca", "Maria, 8 anos", AGORA);
        ok("criança pede responsável", pedeResp.contains("Maria, 8 anos") && pedeResp.contains("responsável"));
        String criancaFim = e.handle("crianca", "Ana Souza", AGORA);
        ok("criança agendada com responsável no aviso", criancaFim.contains("Maria")
                && store.avisos.stream().anyMatch(a -> a.conversa().equals("crianca") && a.resumo().contains("Ana Souza")));

        // 9. Fora de horário: atende e avisa que o humano volta depois
        Instant madrugada = ZonedDateTime.of(2026, 12, 10, 2, 0, 0, 0, FlowEngine.FUSO).toInstant();
        String fora = e.handle("madrugada", "quanto custa?", madrugada);
        ok("fora de horário atende e registra", fora.contains("fora do horário de atendimento humano") && fora.contains("R$ 179"));

        // 10. Pedido de humano
        String humano = e.handle("humano", "quero falar com o professor", AGORA);
        ok("pedido de humano vira handoff", humano.contains("chamei o professor")
                && store.avisos.stream().anyMatch(a -> a.tipo().equals("HANDOFF") && a.conversa().equals("humano")));

        // Extras da especificação
        ok("FAQ do kimono", e.handle("faq", "precisa de kimono na primeira aula?", AGORA).contains("não precisa ter kimono"));
        ok("aluno atual com recado", e.handle("aluno", "sou aluno e vou faltar hoje", AGORA).contains("Recado registrado"));
        ok("plano anual fora da base não é inventado", e.handle("anual", "quanto custa o plano anual?", AGORA).contains("não tenho cadastrado"));

        // Lotação: turma cheia não recebe experimental
        var turma = kb.turma("jj-adulto-noite").orElseThrow();
        String data = turma.proximaData(DIA).toString();
        ConversationStore cheio = ConversationStore.emMemoria();
        for (int i = 0; i < turma.lotacaoExperimental(); i++) cheio.agendamentos.add(new Booking("x" + i, turma.id(), data, "Aluno " + i));
        FlowEngine eCheio = new FlowEngine(kb, cheio);
        eCheio.handle("tarde", "quero jiu-jitsu", AGORA); eCheio.handle("tarde", "adulto", AGORA);
        eCheio.handle("tarde", "do zero", AGORA);
        ok("lotação bloqueia a turma cheia", eCheio.handle("tarde", "noite", AGORA).contains("lotaram"));

        // Follow-up no máximo 3
        e.handle("frio", "quero muay thai", AGORA);
        ok("follow-up 1", s.followUp("frio", Scheduler.Tipo.SEM_AGENDAMENTO, AGORA).isPresent());
        ok("follow-up 2", s.followUp("frio", Scheduler.Tipo.SEM_AGENDAMENTO, AGORA).isPresent());
        ok("follow-up 3", s.followUp("frio", Scheduler.Tipo.SEM_AGENDAMENTO, AGORA).isPresent());
        ok("quarto follow-up não existe e a conversa esfria",
                s.followUp("frio", Scheduler.Tipo.SEM_AGENDAMENTO, AGORA).isEmpty() && store.get("frio").state == State.COLD);

        // HMAC da Meta, falha fechada
        byte[] corpo = "{\"entry\":[]}".getBytes(StandardCharsets.UTF_8);
        String assinatura = Guards.HmacVerifier.sign("segredo-de-teste", corpo);
        ok("HMAC válido aceita", Guards.HmacVerifier.valid("segredo-de-teste", corpo, assinatura));
        ok("HMAC adulterado recusa", !Guards.HmacVerifier.valid("segredo-de-teste", "{\"entry\":[1]}".getBytes(StandardCharsets.UTF_8), assinatura));
        ok("HMAC sem segredo falha fechada", !Guards.HmacVerifier.valid("", corpo, assinatura));
        ok("HMAC sem cabeçalho falha fechada", !Guards.HmacVerifier.valid("segredo-de-teste", corpo, null));

        // Deduplicação
        Guards.DedupGuard d = new Guards.DedupGuard(Duration.ofHours(24));
        ok("dedup aceita a primeira vez", d.firstTime("wamid.1", AGORA));
        ok("dedup recusa a repetição", !d.firstTime("wamid.1", AGORA.plusSeconds(30)));
        ok("dedup recusa ID vazio", !d.firstTime("", AGORA));

        // OutputGuard
        Guards.OutputGuard g = new Guards.OutputGuard(kb);
        ok("guard bloqueia preço inventado", !g.ok("Só R$ 99 por mês."));
        ok("guard bloqueia horário inventado", !g.ok("Turma às 15h30."));
        ok("guard aceita preço e horário da base", g.ok("Completo por R$ 229, turma às 19h00."));

        // Integrações desligadas sem ambiente, sem fingir produção
        Config semChaves = Config.from(Map.of());
        ok("Meta desligada sem variáveis", !semChaves.whatsappPronto()
                && !new Clients.WhatsAppClient(semChaves).enabled());
        ok("Gemini desligado sem variáveis", !semChaves.geminiPronto()
                && new Clients.GeminiClient(semChaves, kb).answerFromBase("oi").isEmpty());
        boolean recusou = false;
        try { new Clients.WhatsAppClient(semChaves).sendText("5500000000000", "oi"); }
        catch (IllegalStateException esperado) { recusou = true; }
        ok("envio de WhatsApp sem chave recusa", recusou);

        // Persistência JSON com escrita atômica e recarga
        Path tmp = Files.createTempDirectory("robi-dojo-teste").resolve("estado.json");
        FlowEngine eArquivo = new FlowEngine(kb, new ConversationStore(tmp));
        agendarAdulto(eArquivo, "persistido", "Rita Alves");
        ConversationStore recarregado = new ConversationStore(tmp);
        ok("estado recarrega do JSON", recarregado.get("persistido").state == State.BOOKED
                && recarregado.agendamentos.size() == 1 && Files.exists(tmp));

        System.out.println("\n" + total + " verificações, todas passaram.");
    }

    static String agendarAdulto(FlowEngine e, String id, String nome) {
        e.handle(id, "oi, queria saber do jiu-jitsu", AGORA);
        e.handle(id, "adulto, para mim", AGORA);
        e.handle(id, "vou começar do zero", AGORA);
        e.handle(id, "noite", AGORA);
        e.handle(id, "1", AGORA);
        return e.handle(id, nome, AGORA);
    }
    static void ok(String nome, boolean condicao) {
        total++;
        if (!condicao) throw new AssertionError("FALHOU: " + nome);
        System.out.println("PASS " + total + ". " + nome);
    }
}
