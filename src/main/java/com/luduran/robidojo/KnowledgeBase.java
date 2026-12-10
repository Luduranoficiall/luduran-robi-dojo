package com.luduran.robidojo;

import java.time.*;
import java.util.*;

/**
 * Base de conhecimento de uma academia. O motor só afirma preço, horário,
 * regra e endereço que estejam aqui. Trocar de academia é trocar esta base,
 * sem bifurcar o motor.
 */
public record KnowledgeBase(String academia, String assistente, String endereco,
        int humanoInicio, int humanoFim, List<Plano> planos, List<Turma> turmas,
        Map<String,String> faq, String formasPagamento, String observacaoMatricula) {

    public record Plano(String nome, String preco, String inclui) {}
    public record Turma(String id, String modalidade, List<DayOfWeek> dias, LocalTime hora,
            String professor, String publico, int lotacaoExperimental) {
        public String diasTexto() {
            Map<DayOfWeek,String> n = Map.of(DayOfWeek.MONDAY,"segunda", DayOfWeek.TUESDAY,"terça",
                DayOfWeek.WEDNESDAY,"quarta", DayOfWeek.THURSDAY,"quinta", DayOfWeek.FRIDAY,"sexta",
                DayOfWeek.SATURDAY,"sábado", DayOfWeek.SUNDAY,"domingo");
            return String.join(" e ", dias.stream().map(n::get).toList());
        }
        public String horaTexto() { return String.format("%dh%02d", hora.getHour(), hora.getMinute()); }
        public String resumo() {
            return modalidade + " " + publico + ", " + diasTexto() + ", às " + horaTexto()
                 + ", com " + professor;
        }
        /** Próxima data futura desta turma a partir do instante dado. */
        public LocalDate proximaData(ZonedDateTime agora) {
            for (int d = 0; d <= 14; d++) {
                LocalDate data = agora.toLocalDate().plusDays(d);
                if (dias.contains(data.getDayOfWeek())
                        && ZonedDateTime.of(data, hora, agora.getZone()).isAfter(agora)) return data;
            }
            throw new IllegalStateException("Turma sem próxima data: " + id);
        }
    }

    public Optional<Turma> turma(String id) {
        return turmas.stream().filter(t -> t.id().equals(id)).findFirst();
    }
    public String planosTexto() {
        StringBuilder b = new StringBuilder();
        for (Plano p : planos) b.append("\n").append(p.nome()).append(": ").append(p.preco())
                .append(". ").append(p.inclui()).append(".");
        return b.toString();
    }
    public String gradeTexto(String modalidade) {
        StringBuilder b = new StringBuilder();
        turmas.stream().filter(t -> modalidade == null || modalidade.isBlank()
                || t.modalidade().equals(modalidade))
              .forEach(t -> b.append("\n").append(t.resumo()).append("."));
        return b.toString();
    }
    /** Contexto enxuto e completo da base, usado só se o Gemini opcional for ligado. */
    public String contexto() {
        return "Academia: " + academia + "\nEndereço: " + endereco + "\nPlanos:" + planosTexto()
             + "\nGrade:" + gradeTexto("") + "\nPagamento: " + formasPagamento
             + "\nMatrícula: " + observacaoMatricula + "\nPerguntas frequentes: " + faq.values();
    }

    /** Academia fictícia completa da demonstração. Nenhum dado aqui é de cliente real. */
    public static KnowledgeBase dojoDemonstracao() {
        List<Plano> planos = List.of(
            new Plano("Essencial", "R$ 179 por mês", "Duas aulas por semana em uma modalidade"),
            new Plano("Completo", "R$ 229 por mês", "Aulas livres em uma modalidade"),
            new Plano("Família", "R$ 379 por mês", "Dois alunos da mesma família, em uma modalidade cada"));
        List<Turma> turmas = List.of(
            new Turma("jj-adulto-noite", "jiu-jitsu", List.of(DayOfWeek.MONDAY, DayOfWeek.WEDNESDAY),
                    LocalTime.of(19, 0), "o professor Rafael", "adulto", 4),
            new Turma("jj-adulto-manha", "jiu-jitsu", List.of(DayOfWeek.TUESDAY, DayOfWeek.THURSDAY),
                    LocalTime.of(7, 0), "o professor Rafael", "adulto", 4),
            new Turma("jj-infantil", "jiu-jitsu", List.of(DayOfWeek.TUESDAY, DayOfWeek.THURSDAY),
                    LocalTime.of(18, 0), "a professora Marina", "infantil", 3),
            new Turma("mt-adulto-noite", "muay thai", List.of(DayOfWeek.MONDAY, DayOfWeek.WEDNESDAY, DayOfWeek.FRIDAY),
                    LocalTime.of(20, 0), "o professor Diego", "adulto", 4),
            new Turma("mt-adulto-tarde", "muay thai", List.of(DayOfWeek.TUESDAY, DayOfWeek.THURSDAY),
                    LocalTime.of(12, 0), "o professor Diego", "adulto", 4),
            new Turma("mt-infantil", "muay thai", List.of(DayOfWeek.FRIDAY),
                    LocalTime.of(18, 0), "a professora Marina", "infantil", 3));
        Map<String,String> faq = new LinkedHashMap<>();
        faq.put("kimono", "Na primeira aula de jiu-jitsu não precisa ter kimono. Venha com roupa confortável de treino e a academia empresta o kimono da aula experimental.");
        faq.put("estacionamento", "Tem estacionamento no local, com vagas na frente da academia.");
        faq.put("feminino", "As turmas adultas são mistas e recebem mulheres e homens. Não há turma exclusivamente feminina cadastrada nesta demonstração.");
        faq.put("avulsa", "A primeira aula é a experimental agendada. Aula avulsa depois dela não está cadastrada na base, então eu confirmo com o professor antes de afirmar qualquer valor.");
        faq.put("familia", "Tem plano Família: R$ 379 por mês, para dois alunos da mesma família, em uma modalidade cada.");
        faq.put("levar", "Para a aula experimental, chegue 15 minutos antes, com roupa confortável de treino, garrafa de água e toalha.");
        faq.put("idade", "A turma infantil de jiu-jitsu recebe crianças de 5 a 12 anos. A turma infantil de muay thai recebe crianças de 7 a 12 anos.");
        return new KnowledgeBase("Dojo Demonstração", "Robi",
            "Rua das Palmeiras, 123, Centro (endereço fictício de demonstração)",
            8, 20, planos, turmas, faq,
            "Pix, transferência ou cartão", "Taxa de matrícula de R$ 50, paga uma única vez.");
    }
}
