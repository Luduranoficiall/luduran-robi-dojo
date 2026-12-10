# Instalação do Robi Dojo

## Demonstração local

Pré-requisito: JDK 21. Nada além disso. Sem Maven e sem baixar biblioteca.

```bash
./test.sh
./run.sh
```

A demonstração abre em http://localhost:8080 . Para outra porta:

```bash
PORT=18099 ./run.sh
```

O estado local fica em `data/robi-dojo.json`, fora do controle de versão. Para apontar outro arquivo, use `ROBI_DOJO_STATE_FILE`.

Se o JDK 21 não estiver no caminho do sistema, aponte o `JAVA_HOME`:

```bash
JAVA_HOME=/caminho/do/jdk21 ./run.sh
```

## Variáveis de ambiente

Só os nomes. Valor de segredo nunca entra em código, documento, log ou conversa.

| Variável | Para que serve | Obrigatória |
|---|---|---|
| `PORT` | Porta HTTP. Padrão 8080. No Render, a plataforma define. | Não |
| `ROBI_DOJO_STATE_FILE` | Arquivo JSON de estado. Em produção, caminho em disco persistente. | Não |
| `WHATSAPP_APP_SECRET` | Segredo do aplicativo da Meta, para validar o HMAC do webhook. | Para WhatsApp |
| `WHATSAPP_ACCESS_TOKEN` | Token da WhatsApp Cloud API. | Para WhatsApp |
| `WHATSAPP_PHONE_NUMBER_ID` | ID do número de WhatsApp da academia na Meta. | Para WhatsApp |
| `META_VERIFY_TOKEN` | Token de verificação escolhido na configuração do webhook. | Para WhatsApp |
| `PROFESSOR_WHATSAPP` | Número do professor que recebe os avisos, em formato internacional. | Para avisos |
| `GEMINI_API_KEY` | Chave do Gemini opcional. Vai só no header, nunca na URL. | Não |
| `ROBI_DOJO_GEMINI_ENABLED` | `true` liga o Gemini opcional. Padrão desligado. | Não |
| `GEMINI_MODEL` | Modelo. Padrão `gemini-2.5-flash`. | Não |

Sem as quatro variáveis da Meta, o programa sobe só a demonstração e o webhook responde 503. Isso é comportamento esperado, não erro.

## Produção em serviço Java

O caminho natural é um serviço que rode processo Java o tempo todo, como o Render em serviço web com Docker, usando o `Dockerfile` deste repositório. Hospedagem só de página estática não serve, porque o webhook precisa de processo vivo.

Passos da implantação real, nesta ordem:

1. Trocar a base fictícia pela base coletada da academia: modalidades, turmas, professores, lotação, planos, endereço, regras e FAQ. Conferir cada preço e cada horário com o professor antes de ligar.
2. Criar o serviço com disco persistente para o arquivo de estado, ou migrar o `ConversationStore` para banco relacional se a academia pedir mais de uma réplica.
3. Cadastrar as variáveis de ambiente no painel da hospedagem, nunca no repositório.
4. No aplicativo da Meta, apontar o webhook para `https://SEU-DOMINIO/webhook`, com o mesmo `META_VERIFY_TOKEN`, e assinar o campo de mensagens.
5. Testar com número de teste: qualificação, agendamento, pergunta fora da base, handoff e aviso ao professor. Só depois ligar o número oficial da academia.
6. Ligar o disparo agendado de lembretes e follow-ups respeitando a janela de atendimento de 24 horas da Meta e modelo aprovado fora dela.
7. Acompanhar a franquia de mensagens da Meta. O agente já responde em uma mensagem completa por turno para não gastar a franquia com resposta fragmentada.

## Conferência rápida

```bash
curl http://localhost:8080/health
```

A resposta diz se o WhatsApp está configurado ou desligado e se o Gemini está ligado ou desligado, sem mostrar segredo nenhum.
