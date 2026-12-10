# Arquitetura do Robi Dojo

## Princípios

Java puro, JDK 21, sem framework web e sem dependência externa. Servidor HTTP com `com.sun.net.httpserver`, cliente HTTP com `java.net.http.HttpClient` e JSON com parser próprio mínimo e auditável. Um processo por instalação, uma academia por processo, configuração só por variável de ambiente.

O núcleo de conversa é determinístico. Preço, horário, regra e endereço saem da base de conhecimento cadastrada, nunca da imaginação de um modelo. O Gemini é opcional, desligado por padrão e, quando ligado, só recebe a pergunta livre junto com a base, com instrução de recusar o que não estiver nela. A resposta dele passa pelo mesmo OutputGuard do fluxo.

## Componentes

| Arquivo | Responsabilidade |
|---|---|
| `Main.java` | Servidor, página de demonstração, endpoints locais, verificação e recebimento do webhook da Meta. |
| `FlowEngine.java` | Máquina de estados: qualificação, horários e planos, agendamento com lotação, remarcação, aluno atual, fora da base e handoff com pausa. Uma mensagem completa por turno. Retorno vazio significa pausa e nada é enviado. |
| `KnowledgeBase.java` | Dados da academia: planos, turmas, professores, lotação, FAQ, endereço e pagamento. Inclui a academia fictícia Dojo Demonstração. |
| `ConversationStore.java` | Conversas, agendamentos, avisos e programados em JSON com escrita atômica. |
| `Scheduler.java` | Follow-up sem agendamento, de falta e pós-experimental, com limite de 3 retomadas sem resposta. |
| `Guards.java` | HMAC da Meta em falha fechada, deduplicação por ID de mensagem, trava de saída e teto diário por conversa. |
| `Clients.java` | WhatsApp Cloud API, Gemini opcional com chave só no header `x-goog-api-key` e avisos ao professor. |
| `Config.java` | Variáveis de ambiente e resumo seguro que nunca mostra valor de segredo. |
| `DemoPage.java` | Página local rotulada como demonstração com dados fictícios, chat e tela do professor. |
| `Json.java` | Parser e escritor JSON mínimos, sem biblioteca externa. |
| `Domain.java` | Estados, conversa, agendamento, aviso e item programado. |

## Máquina de estados

Estados: `NEW`, `ASK_MODALITY`, `ASK_AUDIENCE`, `ASK_EXPERIENCE`, `ASK_PERIOD`, `OFFERED`, `ASK_NAME`, `ASK_CHILD`, `ASK_GUARDIAN`, `BOOKED`, `HANDOFF` e `COLD`.

Perguntas de preço, grade, endereço e FAQ são respondidas da base em qualquer ponto seguro do fluxo, sem perder o estado. Pedido de humano, parceria, imprensa, reclamação, desconto e assunto pessoal de pagamento disparam handoff imediato. A lotação é conferida ao oferecer, ao escolher e ao confirmar, porque outra conversa pode fechar a última vaga no meio do caminho.

As datas oferecidas são a próxima ocorrência futura real de cada turma no fuso `America/Sao_Paulo`. Se o período pedido não tiver turma para aquele perfil, o agente diz isso e mostra as turmas reais da base, sem inventar horário.

## Segurança e conformidade

1. Webhook em falha fechada. Sem todas as variáveis da Meta, o POST responde 503. Com as variáveis, assinatura `X-Hub-Signature-256` inválida ou ausente responde 401 e nada é processado. A comparação de assinatura é em tempo constante.
2. Deduplicação por ID de mensagem em janela de 24 horas, porque a Meta reenvia eventos.
3. Segredos só por variável de ambiente. Nenhuma chave em código, em arquivo do repositório, em log ou em URL.
4. OutputGuard bloqueia preço em reais e horário que não estejam na base, além de promessa de desconto especial e resultado garantido.
5. Teto de 120 mensagens por conversa por dia no servidor, mensagem da demonstração limitada a 1000 caracteres e corpo do webhook limitado a 256 KB.
6. LGPD: o registro guarda só o necessário para atender e agendar. Exclusão sob pedido é repassada ao professor, que é o controlador dos dados da academia. Isolamento por instalação: uma academia não enxerga a base nem as conversas de outra.
7. Nada de mensagem em massa para lista fria. Follow-up só para quem chamou a academia, no máximo 3 retomadas sem resposta.

## Persistência

Um arquivo JSON, gravado em arquivo temporário no mesmo diretório e trocado com `ATOMIC_MOVE`, com reserva para troca comum onde o sistema de arquivos não suportar a operação atômica. Suficiente para a demonstração e para academia pequena em um processo só. Não é banco para várias réplicas escrevendo ao mesmo tempo. A troca por banco relacional, quando a primeira implantação pedir, fica contida no `ConversationStore` e não toca nos fluxos.

## Limites reais desta versão

1. A Meta e o Gemini não foram testados ao vivo nesta construção, porque não há chave de academia aqui. O código, a falha fechada e a recusa sem chave estão testados. O teste ao vivo exige número de teste, aplicativo da Meta e as variáveis de ambiente.
2. Lembretes e follow-ups são gerados, registrados e testados. O disparo agendado em produção ainda precisa do laço de relógio do servidor de produção, respeitando a janela de atendimento de 24 horas da Meta e modelo aprovado quando a conversa estiver fora dela. Isso entra na implantação real, com a conta da academia.
3. A configuração da academia é a base de conhecimento montada pela Luduran a partir da coleta, como prevê a especificação da versão 1. Não há painel de edição para a academia nesta versão.
4. O entendimento do núcleo é por fluxo e palavras da base, em português. Pergunta muito fora do padrão cai na resposta segura de confirmar com o professor, ou no Gemini opcional quando ele for ligado.
5. Áudio, imagem e documento do WhatsApp não são interpretados. O webhook ignora mensagem que não seja texto.
6. Uma academia por processo. Várias academias pedem uma instalação por academia ou a evolução para multiempresa com banco.
