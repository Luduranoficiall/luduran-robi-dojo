package com.luduran.robidojo;

import com.luduran.robidojo.Domain.*;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;

/**
 * Persistência em um arquivo JSON com escrita atômica: grava em arquivo
 * temporário no mesmo diretório e troca com ATOMIC_MOVE. Suficiente para a
 * demonstração e para academia pequena. A interface de uso é esta classe,
 * então trocar por banco relacional depois não toca nos fluxos.
 */
public final class ConversationStore {
    private final Path file;
    public final Map<String,Conversation> conversas = new LinkedHashMap<>();
    public final List<Booking> agendamentos = new ArrayList<>();
    public final List<Notice> avisos = new ArrayList<>();
    public final List<Scheduled> programados = new ArrayList<>();

    public ConversationStore(Path file) {
        this.file = file;
        if (file != null && Files.exists(file)) load();
    }
    public static ConversationStore emMemoria() { return new ConversationStore(null); }

    public synchronized Conversation get(String id) {
        return conversas.computeIfAbsent(id, Conversation::new);
    }
    public synchronized void reset(String id) {
        conversas.remove(id);
        agendamentos.removeIf(b -> b.conversa.equals(id));
        avisos.removeIf(a -> a.conversa().equals(id));
        programados.removeIf(p -> p.conversa().equals(id));
        save();
    }
    public synchronized long lotacao(String turma, String data) {
        return agendamentos.stream().filter(b -> b.turma.equals(turma) && b.data.equals(data)
                && (b.status.equals("AGENDADO") || b.status.equals("CONFIRMADO"))).count();
    }
    public synchronized Optional<Booking> agendamentoAtivo(String conversa) {
        for (int i = agendamentos.size() - 1; i >= 0; i--) {
            Booking b = agendamentos.get(i);
            if (b.conversa.equals(conversa) && (b.status.equals("AGENDADO") || b.status.equals("CONFIRMADO")))
                return Optional.of(b);
        }
        return Optional.empty();
    }

    public synchronized void save() {
        if (file == null) return;
        try {
            Files.createDirectories(file.toAbsolutePath().getParent());
            Path tmp = file.resolveSibling(file.getFileName() + ".tmp");
            Files.writeString(tmp, Json.write(toJson()), StandardCharsets.UTF_8);
            try {
                Files.move(tmp, file, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
            } catch (AtomicMoveNotSupportedException e) {
                Files.move(tmp, file, StandardCopyOption.REPLACE_EXISTING);
            }
        } catch (IOException e) {
            throw new IllegalStateException("Falha ao persistir o estado: " + e.getMessage(), e);
        }
    }
    private Map<String,Object> toJson() {
        List<Object> cs = new ArrayList<>();
        for (Conversation c : conversas.values()) {
            Map<String,Object> m = new LinkedHashMap<>();
            m.put("id", c.id); m.put("state", c.state.name()); m.put("modalidade", c.modalidade);
            m.put("publico", c.publico); m.put("experiencia", c.experiencia); m.put("periodo", c.periodo);
            m.put("nome", c.nome); m.put("criancaNome", c.criancaNome); m.put("criancaIdade", c.criancaIdade);
            m.put("responsavel", c.responsavel); m.put("turmaEscolhida", c.turmaEscolhida);
            m.put("dataEscolhida", c.dataEscolhida); m.put("opcoes", c.opcoes); m.put("historico", c.historico);
            m.put("handoffAteEpoch", c.handoffAteEpoch); m.put("followUps", c.followUps);
            m.put("ultimaPerguntaSemBase", c.ultimaPerguntaSemBase); cs.add(m);
        }
        List<Object> bs = new ArrayList<>();
        for (Booking b : agendamentos) bs.add(Map.of("conversa", b.conversa, "turma", b.turma,
                "data", b.data, "status", b.status, "aluno", b.aluno));
        List<Object> as = new ArrayList<>();
        for (Notice a : avisos) as.add(Map.of("tipo", a.tipo(), "conversa", a.conversa(),
                "resumo", a.resumo(), "quando", a.quando()));
        List<Object> ps = new ArrayList<>();
        for (Scheduled p : programados) ps.add(Map.of("tipo", p.tipo(), "conversa", p.conversa(),
                "quando", p.quando(), "texto", p.texto()));
        return Map.of("conversas", cs, "agendamentos", bs, "avisos", as, "programados", ps);
    }
    private void load() {
        try {
            Map<String,Object> root = Json.object(Files.readString(file, StandardCharsets.UTF_8));
            for (Object o : Json.listOf(root.get("conversas"))) {
                Map<String,Object> m = Json.mapOf(o); Conversation c = new Conversation(Json.str(m, "id"));
                c.state = State.valueOf(Json.str(m, "state")); c.modalidade = Json.str(m, "modalidade");
                c.publico = Json.str(m, "publico"); c.experiencia = Json.str(m, "experiencia");
                c.periodo = Json.str(m, "periodo"); c.nome = Json.str(m, "nome");
                c.criancaNome = Json.str(m, "criancaNome"); c.criancaIdade = Json.str(m, "criancaIdade");
                c.responsavel = Json.str(m, "responsavel"); c.turmaEscolhida = Json.str(m, "turmaEscolhida");
                c.dataEscolhida = Json.str(m, "dataEscolhida");
                Json.listOf(m.get("opcoes")).forEach(x -> c.opcoes.add(String.valueOf(x)));
                Json.listOf(m.get("historico")).forEach(x -> c.historico.add(String.valueOf(x)));
                c.handoffAteEpoch = (long) num(m, "handoffAteEpoch"); c.followUps = (int) num(m, "followUps");
                c.ultimaPerguntaSemBase = Json.str(m, "ultimaPerguntaSemBase");
                conversas.put(c.id, c);
            }
            for (Object o : Json.listOf(root.get("agendamentos"))) {
                Map<String,Object> m = Json.mapOf(o);
                Booking b = new Booking(Json.str(m,"conversa"), Json.str(m,"turma"), Json.str(m,"data"), Json.str(m,"aluno"));
                b.status = Json.str(m, "status"); agendamentos.add(b);
            }
            for (Object o : Json.listOf(root.get("avisos"))) {
                Map<String,Object> m = Json.mapOf(o);
                avisos.add(new Notice(Json.str(m,"tipo"), Json.str(m,"conversa"), Json.str(m,"resumo"), Json.str(m,"quando")));
            }
            for (Object o : Json.listOf(root.get("programados"))) {
                Map<String,Object> m = Json.mapOf(o);
                programados.add(new Scheduled(Json.str(m,"tipo"), Json.str(m,"conversa"), Json.str(m,"quando"), Json.str(m,"texto")));
            }
        } catch (IOException e) {
            throw new IllegalStateException("Falha ao ler o estado: " + e.getMessage(), e);
        }
    }
    private static double num(Map<String,Object> m, String k) {
        return m.get(k) instanceof Number n ? n.doubleValue() : 0;
    }
}
