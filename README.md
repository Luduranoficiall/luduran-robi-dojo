# Robi Dojo

Eu desenvolvo o Robi Dojo para academias de luta que perdem aluno porque o professor está no tatame e não consegue parar a aula para responder o WhatsApp. O agente responde em segundos, tira as dúvidas sobre horários e planos, qualifica o interessado, agenda a aula experimental com controle de lotação e manda o resumo para o professor.

Ele é a vertical de lutas do Luduranoficiall.AI, o agente de IA que eu já vendo e implanto para os meus clientes. Mesmo núcleo, com base de conhecimento, fluxos e vocabulário próprios do tatame.

## O que esta versão é, com honestidade

Esta é uma versão real e testável em Java puro, com uma demonstração local que roda o mesmo motor de conversa do webhook. A academia da demonstração é fictícia, os dados são fictícios e a página diz isso na tela.

A integração com a Meta e o Gemini opcional estão prontos no código e desligados sem variável de ambiente. Sem chave, o webhook falha fechada e nenhum envio de WhatsApp acontece. Eu não finjo WhatsApp de produção sem as chaves da academia.

## O que eu entrego no produto

1. Atendimento automático no WhatsApp oficial da academia, 24 horas, em uma mensagem completa por turno.
2. Respostas sobre modalidades, grade de horários, planos, endereço e regras, sempre a partir da base cadastrada daquela academia. Fora da base, o agente diz que vai confirmar, registra a pergunta e avisa o professor. Ele nunca inventa preço ou horário.
3. Qualificação curta: modalidade, adulto ou criança, experiência e período preferido.
4. Agendamento de aula experimental com lotação máxima por turma, nome do aluno e, para criança, idade e nome do responsável.
5. Lembrete no dia anterior e no dia da aula, remarcação pelo próprio chat e follow-up de quem não agendou, de quem faltou e de quem fez a experimental, com limite firme de 3 retomadas sem resposta.
6. Aviso ao professor com o resumo de cada agendamento, pergunta sem base, remarcação e conversa que precisa de humano.
7. Handoff com pausa: quando a pessoa pede o professor, ou o assunto é parceria, reclamação ou negociação fora dos planos, o agente chama o professor, passa o resumo e fica em silêncio naquela conversa.
8. Fluxo de aluno atual para grade, regras e recado de falta ou reposição. Assunto pessoal de pagamento vai para o professor.

Fora da versão 1: cobrança dentro do WhatsApp, controle financeiro, presença e graduação, mensagem em massa para lista fria e ligação de voz. O atendimento é 100% por texto.

## Investimento

O Robi Dojo usa o preço oficial do Luduranoficiall.AI, sempre a partir de, nunca valor fechado.

| Opção | Preço |
|---|---|
| Luduranoficiall.AI, setup | De R$ 1.500 a R$ 8.000, conforme o escopo da academia |
| Mensalidade do agente | A partir de R$ 350/mês |
| Por assinatura | Entrada a partir de R$ 750 + R$ 497/mês, mínimo de 12 meses, operação e suporte incluídos |
| English | Setup from US$ 300 + agent monthly fee from US$ 60/month |
| Español | Setup desde € 250 + mensualidad del agente desde € 50/mes |

Pagamento em 40/30/30 por Pix, transferência ou cartão. Contrato PJ formal, com sigilo, conformidade com a LGPD e Nota Fiscal. A franquia e as tarifas de mensagem da Meta seguem as regras da própria Meta e eu explico o custo esperado antes de fechar o escopo.

Para contratar, fale comigo no WhatsApp oficial +55 12 99626-2600, neste link: https://wa.me/5512996262600 Eu atendo de segunda a sexta, das 9h às 17h, horário de Brasília. O atendimento de 24 horas é do sistema que eu entrego para a academia.

## Rodar a demonstração local

Pré-requisito único: JDK 21. Sem Maven, sem framework e sem dependência externa.

```bash
./test.sh
./run.sh
```

Depois abra http://localhost:8080 no navegador. Converse como um interessado do Dojo Demonstração e veja a tela do professor ao lado, com agendamentos, avisos, lembretes e follow-ups da conversa.

Roteiro rápido de teste:

1. Mande "oi, queria saber do jiu-jitsu" e responda adulto, do zero, noite, 1 e o seu nome.
2. Pergunte "quanto custa?" e confira os três planos da base fictícia.
3. Pergunte "vocês têm sauna?" e confira que o agente não inventa e avisa o professor.
4. Peça "quero falar com o professor" e confira o handoff com pausa.

## Qualidade

A bateria em `src/test/java` roda 41 verificações reais: os 10 cenários da especificação, preço da base, horário, fora da base, handoff, remarcação, falta, pós-experimental, criança com responsável, fora de horário e pedido de humano, mais HMAC válido, adulterado e sem segredo, deduplicação, lotação, limite de follow-up, trava de saída contra preço e horário inventados, integrações desligadas sem chave e persistência JSON com recarga.

Documentação completa em `docs/arquitetura.md` e `docs/instalacao.md`.

## Quem faz

Eu sou Lucas Soares Duran, fundador e engenheiro-chefe da Luduranoficiall, CNPJ MEI 65.222.435/0001-26. A empresa é de São José dos Campos, 100% home office, atendendo todo o Brasil. Site: https://www.luduranoficiall.com e perfil no Google Maps: https://maps.google.com/maps?cid=13409045642035156455
