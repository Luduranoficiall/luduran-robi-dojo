package com.luduran.robidojo;

import java.util.*;

public final class Domain {
    private Domain() {}

    public enum State { NEW, ASK_MODALITY, ASK_AUDIENCE, ASK_EXPERIENCE, ASK_PERIOD,
        OFFERED, ASK_NAME, ASK_CHILD, ASK_GUARDIAN, BOOKED, HANDOFF, COLD }

    public static final class Conversation {
        public String id = "";
        public State state = State.NEW;
        public String modalidade = "", publico = "", experiencia = "", periodo = "";
        public String nome = "", criancaNome = "", criancaIdade = "", responsavel = "";
        public String turmaEscolhida = "", dataEscolhida = "";
        public List<String> opcoes = new ArrayList<>(); // cada item: turmaId|AAAA-MM-DD
        public List<String> historico = new ArrayList<>();
        public long handoffAteEpoch = 0;
        public int followUps = 0;
        public String ultimaPerguntaSemBase = "";
        public Conversation() {}
        public Conversation(String id) { this.id = id; }
    }

    public static final class Booking {
        public String conversa = "", turma = "", data = "", status = "AGENDADO", aluno = "";
        public Booking() {}
        public Booking(String c, String t, String d, String aluno) {
            conversa = c; turma = t; data = d; this.aluno = aluno;
        }
    }

    public record Notice(String tipo, String conversa, String resumo, String quando) {}
    public record Scheduled(String tipo, String conversa, String quando, String texto) {}
}
