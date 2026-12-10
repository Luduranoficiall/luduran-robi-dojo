package com.luduran.robidojo;

import com.luduran.robidojo.Domain.*;
import com.luduran.robidojo.KnowledgeBase.Turma;
import java.text.Normalizer;
import java.time.*;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.function.Function;
import java.util.regex.*;

/**
 * Máquina de estados dos fluxos da especificação: qualificação, horários e
 * planos, agendamento de aula experimental com lotação, follow-up com limite
 * de 3, aluno atual e handoff com pausa.
 *
 * O núcleo é determinístico e só afirma o que está na base. O modelo de IA
 * opcional, quando ligado por variável de ambiente, só recebe pergunta livre
 * junto com a base, e a resposta dele passa pelo mesmo OutputGuard. Sem chave,
 * ele não existe e o fluxo continua completo.
 *
 * Uma mensagem completa por turno. Retorno vazio significa conversa em pausa
 * de handoff, e nada deve ser enviado.
 */
public final class FlowEngine {
    public static final ZoneId FUSO = ZoneId.of("America/Sao_Paulo");
    private static final DateTimeFormatter DATA = DateTimeFormatter.ofPattern("dd/MM/yyyy");
    private final KnowledgeBase kb;
    private final ConversationStore store;
    private final Guards.OutputGuard guard;
    private final Function<String,Optional<String>> textoLivre; // pode ser nulo
    private final Duration pausaHandoff;

    public FlowEngine(KnowledgeBase kb, ConversationStore store) { this(kb, store, null, Duration.ofHours(12)); }
    public FlowEngine(KnowledgeBase kb, ConversationStore store,
            Function<String,Optional<String>> textoLivre, Duration pausaHandoff) {
        this.kb = kb; this.store = store; this.guard = new Guards.OutputGuard(kb);
        this.textoLivre = textoLivre; this.pausaHandoff = pausaHandoff;
    }
    public KnowledgeBase kb() { return kb; }
    public ConversationStore store() { return store; }

    public synchronized String handle(String conversaId, String mensagem, Instant agora) {
        Conversation c = store.get(conversaId);
        ZonedDateTime z = agora.atZone(FUSO);
        String raw = mensagem == null ? "" : mensagem.trim();
        String t = norm(raw);
        if (c.state == State.HANDOFF) {
            if (agora.getEpochSecond() < c.handoffAteEpoch) return "";
            c.state = State.NEW;
        }
        c.historico.add("pessoa: " + raw);
        String resposta = decidir(c, raw, t, z, agora);
        resposta = guard.apply(resposta);
        c.historico.add("robi: " + resposta);
        if (c.historico.size() > 40) c.historico = new ArrayList<>(c.historico.subList(c.historico.size() - 40, c.historico.size()));
        store.save();
        return resposta;
    }

    private String decidir(Conversation c, String raw, String t, ZonedDateTime z, Instant agora) {
        String fora = foraDoHorario(z) ? "Estou fora do horário de atendimento humano da academia, mas eu sigo atendendo por aqui e deixo tudo registrado para o professor. " : "";

        if (tem(t, "falar com o professor", "falar com professor", "humano", "atendente",
                "pessoa de verdade", "parceria", "imprensa", "reclamacao", "reclamar",
                "desconto", "negociar", "vencimento da minha", "minha mensalidade", "cancelar meu plano"))
            return handoff(c, raw, agora, z);

        if (tem(t, "remarcar", "nao vou conseguir", "nao vou poder", "nao vou ir") && store.agendamentoAtivo(c.id).isPresent()) {
            Booking b = store.agendamentoAtivo(c.id).orElseThrow();
            b.status = "REMARCADO";
            avisar("REMARCACAO", c, "Pediu remarcação da aula de " + b.data + " da turma " + b.turma + ".", z);
            return "Sem problema, eu cancelei aquele horário e já te mostro os próximos disponíveis.\n" + oferecer(c, z);
        }

        boolean coletando = c.state == State.ASK_NAME || c.state == State.ASK_CHILD || c.state == State.ASK_GUARDIAN;
        if (!coletando) {
            if (tem(t, "plano anual", "anual")) return fora + semBase(c, raw, z);
            if (tem(t, "quanto custa", "preco", "valor", "mensalidade", "planos", "plano"))
                return fora + "Os planos cadastrados do " + kb.academia() + " são estes:" + kb.planosTexto()
                     + "\n" + kb.observacaoMatricula() + " Formas de pagamento: " + kb.formasPagamento()
                     + ". Quer que eu agende uma aula experimental para você conhecer a academia?";
            String faq = faq(t);
            if (faq != null) return fora + faq;
            if (tem(t, "endereco", "onde fica", "localizacao"))
                return fora + "O " + kb.academia() + " fica em " + kb.endereco() + ".";
            if (tem(t, "horario", "horarios", "grade", "que horas", "turmas")) {
                String m = modalidade(t);
                if (!m.isBlank()) c.modalidade = m;
                return fora + "A grade cadastrada" + (m.isBlank() ? "" : " de " + m) + " é esta:"
                     + kb.gradeTexto(m) + "\nQuer que eu agende uma aula experimental em um desses horários?";
            }
            if (tem(t, "sou aluno", "ja sou aluno", "aluno atual")) {
                if (tem(t, "falta", "faltar", "reposicao", "repor")) {
                    avisar("ALUNO", c, "Aluno atual deixou recado: " + raw, z);
                    return fora + "Recado registrado para a recepção e para o professor. A grade de hoje segue a grade cadastrada:" + kb.gradeTexto(c.modalidade);
                }
                return fora + "Que bom te ver por aqui. Eu respondo a grade, as regras e os recados para a recepção. Assunto pessoal de pagamento eu passo direto para o professor. O que você precisa?";
            }
        }

        String m = modalidade(t);
        if (!m.isBlank() && (c.state == State.NEW || c.state == State.ASK_MODALITY)) {
            c.modalidade = m; c.state = State.ASK_AUDIENCE;
            return fora + apresentar() + " Você procura " + m + " para adulto ou para criança?";
        }

        switch (c.state) {
            case ASK_AUDIENCE -> {
                if (tem(t, "crianca", "filho", "filha", "infantil", "menino", "menina")) c.publico = "infantil";
                else if (tem(t, "adulto", "para mim", "eu mesmo", "eu")) c.publico = "adulto";
                else return "Só para eu indicar a turma certa: a aula é para adulto ou para criança?";
                c.state = State.ASK_EXPERIENCE;
                return c.publico.equals("infantil")
                    ? "Perfeito. A criança já treinou alguma luta antes ou vai começar do zero?"
                    : "Perfeito. Você já treinou alguma luta antes ou vai começar do zero?";
            }
            case ASK_EXPERIENCE -> {
                c.experiencia = raw; c.state = State.ASK_PERIOD;
                return "Anotado. Qual período funciona melhor para você: manhã, tarde ou noite?";
            }
            case ASK_PERIOD -> {
                c.periodo = tem(t, "manha") ? "manhã" : tem(t, "tarde") ? "tarde" : tem(t, "noite") ? "noite" : raw;
                return oferecer(c, z);
            }
            case OFFERED -> {
                Matcher n = Pattern.compile("\\b([1-9])\\b").matcher(t);
                if (!n.find()) return "Me responde só com o número do horário que você prefere, por favor.\n" + listaOpcoes(c);
                int idx = Integer.parseInt(n.group(1)) - 1;
                if (idx < 0 || idx >= c.opcoes.size()) return "Esse número não está na lista. Escolhe um destes:\n" + listaOpcoes(c);
                String[] partes = c.opcoes.get(idx).split("\\|");
                Turma turma = kb.turma(partes[0]).orElseThrow();
                if (store.lotacao(partes[0], partes[1]) >= turma.lotacaoExperimental())
                    return "Esse horário acabou de lotar para aula experimental. Te mostro os que seguem livres.\n" + oferecer(c, z);
                c.turmaEscolhida = partes[0]; c.dataEscolhida = partes[1];
                if (c.publico.equals("infantil")) { c.state = State.ASK_CHILD; return "Ótima escolha. Qual é o nome da criança e a idade dela? Exemplo: Maria, 8 anos."; }
                c.state = State.ASK_NAME; return "Ótima escolha. Qual é o seu nome completo para eu reservar a vaga?";
            }
            case ASK_CHILD -> {
                Matcher idade = Pattern.compile("([0-9]{1,2})\\s*anos?").matcher(t);
                if (!idade.find()) return "Me passa o nome da criança e a idade, por favor. Exemplo: Maria, 8 anos.";
                c.criancaIdade = idade.group(1);
                c.criancaNome = raw.replaceAll("(?i)[,]?\\s*[0-9]{1,2}\\s*anos?.*$", "").trim();
                if (c.criancaNome.isBlank()) return "Faltou o nome da criança. Como ela se chama?";
                c.state = State.ASK_GUARDIAN;
                return "Anotado: " + c.criancaNome + ", " + c.criancaIdade + " anos. Qual é o nome completo do responsável que vai acompanhar?";
            }
            case ASK_GUARDIAN -> { c.responsavel = raw; c.nome = raw; return confirmar(c, z); }
            case ASK_NAME -> { c.nome = raw; return confirmar(c, z); }
            default -> { }
        }

        if (tem(t, "agendar", "experimental", "quero treinar", "quero comecar", "matricula", "quero fazer aula", "quero conhecer")) {
            if (c.modalidade.isBlank()) { c.state = State.ASK_MODALITY; return fora + apresentar() + " Você quer jiu-jitsu ou muay thai?"; }
            if (c.publico.isBlank()) { c.state = State.ASK_AUDIENCE; return "A aula de " + c.modalidade + " é para adulto ou para criança?"; }
            return oferecer(c, z);
        }
        if (raw.contains("?") || tem(t, "voces tem", "tem sauna", "sauna", "piscina", "musculacao", "nutricionista"))
            return fora + semBase(c, raw, z);
        if (c.state == State.BOOKED)
            return "Sua aula experimental segue registrada. Se precisar remarcar, é só me dizer que quer remarcar. Posso te passar também os planos e a grade.";
        c.state = State.ASK_MODALITY;
        return fora + apresentar() + " Eu te passo horários e planos e agendo a aula experimental. Você procura jiu-jitsu ou muay thai?";
    }

    private String apresentar() {
        return "Olá, eu sou o " + kb.assistente() + ", assistente virtual do " + kb.academia() + ".";
    }
    private boolean foraDoHorario(ZonedDateTime z) {
        return z.getHour() < kb.humanoInicio() || z.getHour() >= kb.humanoFim();
    }
    private String semBase(Conversation c, String raw, ZonedDateTime z) {
        if (textoLivre != null) {
            Optional<String> livre = textoLivre.apply(raw);
            if (livre.isPresent() && guard.ok(livre.get()) && !livre.get().isBlank()) return livre.get();
        }
        c.ultimaPerguntaSemBase = raw;
        avisar("FORA_DA_BASE", c, "Pergunta sem resposta na base, sem invenção: " + raw, z);
        return "Isso eu não tenho cadastrado na base da academia, então eu não vou inventar. Registrei a sua pergunta e avisei o professor para ele confirmar no horário de atendimento, das "
             + kb.humanoInicio() + "h às " + kb.humanoFim() + "h. Enquanto isso, eu posso te passar a grade, os planos ou agendar a aula experimental.";
    }
    private String handoff(Conversation c, String raw, Instant agora, ZonedDateTime z) {
        c.state = State.HANDOFF;
        c.handoffAteEpoch = agora.plus(pausaHandoff).getEpochSecond();
        avisar("HANDOFF", c, "Assuma a conversa. Motivo: " + raw + ". Resumo: modalidade "
                + vazio(c.modalidade) + ", público " + vazio(c.publico) + ", experiência "
                + vazio(c.experiencia) + ", nome " + vazio(c.nome) + ".", z);
        return "Claro. Eu chamei o professor e passei para ele o resumo do que a gente já conversou. Ele responde por aqui no horário de atendimento, das "
             + kb.humanoInicio() + "h às " + kb.humanoFim() + "h. Eu fico em pausa nesta conversa para não atrapalhar.";
    }
    private String oferecer(Conversation c, ZonedDateTime z) {
        List<Turma> candidatas = kb.turmas().stream()
            .filter(t -> c.modalidade.isBlank() || t.modalidade().equals(c.modalidade))
            .filter(t -> c.publico.isBlank() || t.publico().equals(c.publico)).toList();
        List<Turma> noPeriodo = candidatas.stream().filter(t -> periodoDe(t).equals(c.periodo)).toList();
        List<Turma> usar = noPeriodo.isEmpty() ? candidatas : noPeriodo;
        c.opcoes = new ArrayList<>();
        for (Turma t : usar) {
            LocalDate d = t.proximaData(z);
            if (store.lotacao(t.id(), d.toString()) < t.lotacaoExperimental()) c.opcoes.add(t.id() + "|" + d);
        }
        if (c.opcoes.isEmpty()) {
            avisar("LOTADO", c, "Sem vaga de experimental nas próximas turmas de " + c.modalidade + ".", z);
            return "As próximas turmas de " + c.modalidade + " já lotaram para aula experimental. Avisei o professor para ele abrir o próximo horário com você.";
        }
        c.state = State.OFFERED;
        String aviso = noPeriodo.isEmpty() && !c.periodo.isBlank()
            ? "No período que você pediu não há turma cadastrada para esse perfil, então eu te mostro as turmas reais da base.\n" : "";
        return aviso + "Estes são os próximos horários com vaga para aula experimental:\n" + listaOpcoes(c)
             + "\nMe responde só com o número do horário que você prefere.";
    }
    private String listaOpcoes(Conversation c) {
        StringBuilder b = new StringBuilder();
        for (int i = 0; i < c.opcoes.size(); i++) {
            String[] p = c.opcoes.get(i).split("\\|");
            Turma t = kb.turma(p[0]).orElseThrow();
            if (i > 0) b.append("\n");
            b.append(i + 1).append(". ").append(t.modalidade()).append(" ").append(t.publico())
             .append(", ").append(LocalDate.parse(p[1]).format(DATA)).append(", às ").append(t.horaTexto())
             .append(", com ").append(t.professor()).append(".");
        }
        return b.toString();
    }
    private String confirmar(Conversation c, ZonedDateTime z) {
        Turma t = kb.turma(c.turmaEscolhida).orElseThrow();
        if (store.lotacao(t.id(), c.dataEscolhida) >= t.lotacaoExperimental())
            return "Esse horário lotou enquanto a gente conversava. Te mostro os que seguem livres.\n" + oferecer(c, z);
        String aluno = c.publico.equals("infantil") ? c.criancaNome : c.nome;
        store.agendamentos.add(new Booking(c.id, t.id(), c.dataEscolhida, aluno));
        c.state = State.BOOKED;
        LocalDate data = LocalDate.parse(c.dataEscolhida);
        store.programados.add(new Scheduled("LEMBRETE_DIA_ANTERIOR", c.id, data.minusDays(1).toString(),
                "Lembrete da aula experimental de " + t.modalidade() + " em " + data.format(DATA) + ", às " + t.horaTexto() + "."));
        store.programados.add(new Scheduled("LEMBRETE_NO_DIA", c.id, data.toString(),
                "Hoje tem a sua aula experimental de " + t.modalidade() + ", às " + t.horaTexto() + ". Você confirma presença?"));
        avisar("AGENDAMENTO", c, "Aula experimental de " + t.modalidade() + " " + t.publico() + " em "
                + data.format(DATA) + ", às " + t.horaTexto() + ". Aluno: " + aluno
                + (c.publico.equals("infantil") ? ", " + c.criancaIdade + " anos, responsável " + c.responsavel : "")
                + ". Experiência: " + vazio(c.experiencia) + ".", z);
        return "Aula experimental agendada, " + aluno + ". " + capitalizar(t.modalidade()) + " " + t.publico()
             + " em " + data.format(DATA) + ", às " + t.horaTexto() + ", com " + t.professor()
             + ", em " + kb.endereco() + ". Chegue 15 minutos antes, com roupa confortável de treino, garrafa de água e toalha. "
             + "Eu te lembro no dia anterior e no dia da aula. Se precisar remarcar, é só me dizer por aqui.";
    }
    void avisar(String tipo, Conversation c, String resumo, ZonedDateTime z) {
        store.avisos.add(new Notice(tipo, c.id, resumo, z.toString()));
    }
    private String faq(String t) {
        for (Map.Entry<String,String> e : kb.faq().entrySet())
            if (t.contains(e.getKey())) return e.getValue();
        if (tem(t, "o que levar", "preciso levar", "roupa")) return kb.faq().get("levar");
        if (tem(t, "quantos anos", "idade minima", "a partir de que idade")) return kb.faq().get("idade");
        return null;
    }
    static String modalidade(String t) {
        if (tem(t, "jiu", "jitsu", "bjj")) return "jiu-jitsu";
        if (tem(t, "muay", "thai", "boxe tailandes")) return "muay thai";
        return "";
    }
    private static String periodoDe(Turma t) {
        int h = t.hora().getHour();
        return h < 12 ? "manhã" : h < 18 ? "tarde" : "noite";
    }
    static boolean tem(String t, String... partes) {
        for (String p : partes) if (t.contains(p)) return true;
        return false;
    }
    static String norm(String s) {
        return Normalizer.normalize(s.toLowerCase(Locale.ROOT), Normalizer.Form.NFD)
                .replaceAll("\\p{M}", "");
    }
    private static String vazio(String s) { return s == null || s.isBlank() ? "não informado" : s; }
    private static String capitalizar(String s) { return s.isBlank() ? s : Character.toUpperCase(s.charAt(0)) + s.substring(1); }
}
