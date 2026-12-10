package com.luduran.robidojo;

import com.luduran.robidojo.Domain.*;
import java.time.*;
import java.util.*;

/**
 * Lembretes e follow-ups. Limite firme de 3 retomadas sem resposta por pessoa.
 * Depois disso a conversa vira fria e nada mais é gerado, para não queimar o
 * número da academia. Quem envia de verdade é o WhatsAppClient, e só quando a
 * integração estiver ligada por variável de ambiente.
 */
public final class Scheduler {
    public enum Tipo { SEM_AGENDAMENTO, FALTA, POS_EXPERIMENTAL }
    public static final int MAXIMO = 3;
    private final FlowEngine engine;
    public Scheduler(FlowEngine engine) { this.engine = engine; }

    public synchronized Optional<String> followUp(String conversaId, Tipo tipo, Instant agora) {
        ConversationStore store = engine.store();
        Conversation c = store.get(conversaId);
        if (c.state == State.HANDOFF || c.state == State.COLD) return Optional.empty();
        if (c.followUps >= MAXIMO) { c.state = State.COLD; store.save(); return Optional.empty(); }
        String modalidade = c.modalidade.isBlank() ? "a modalidade que você procura" : c.modalidade;
        String texto = switch (tipo) {
            case SEM_AGENDAMENTO -> "Olá, aqui é o " + engine.kb().assistente() + ", do " + engine.kb().academia()
                + ". Você perguntou sobre " + modalidade + " e eu guardei os próximos horários de aula experimental. Quer que eu te mostre as opções, sem compromisso?";
            case FALTA -> {
                store.agendamentoAtivo(conversaId).ifPresent(b -> b.status = "FALTOU");
                c.state = State.ASK_PERIOD;
                yield "Olá, aqui é o " + engine.kb().assistente() + ", do " + engine.kb().academia()
                    + ". Sentimos a sua falta na aula experimental de " + modalidade
                    + ". Acontece. Quer que eu reserve um novo horário? Me diz o melhor período: manhã, tarde ou noite.";
            }
            case POS_EXPERIMENTAL -> {
                store.agendamentoAtivo(conversaId).ifPresent(b -> b.status = "COMPARECEU");
                yield "Olá, aqui é o " + engine.kb().assistente() + ", do " + engine.kb().academia()
                    + ". Como foi a aula experimental de " + modalidade + "? Os planos cadastrados são estes:"
                    + engine.kb().planosTexto() + "\nSe quiser, eu chamo o professor para fechar a matrícula com você por aqui.";
            }
        };
        texto = new Guards.OutputGuard(engine.kb()).apply(texto);
        c.followUps++;
        if (c.followUps >= MAXIMO) { /* a terceira sai, a quarta já não existe */ }
        store.programados.add(new Scheduled("FOLLOWUP_" + tipo.name(), conversaId,
                agora.atZone(FlowEngine.FUSO).toString(), texto));
        store.save();
        return Optional.of(texto);
    }

    /** Lembretes e follow-ups já programados para uma conversa, para a tela do professor. */
    public List<Scheduled> programados(String conversaId) {
        return engine.store().programados.stream().filter(p -> p.conversa().equals(conversaId)).toList();
    }
}
