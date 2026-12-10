package com.luduran.robidojo;

/** Página local de demonstração. Roda o mesmo FlowEngine do webhook, sem WhatsApp de produção. */
public final class DemoPage {
    private DemoPage() {}
    public static final String HTML = """
<!DOCTYPE html>
<html lang="pt-BR">
<head>
<meta charset="utf-8">
<meta name="viewport" content="width=device-width, initial-scale=1">
<title>Robi Dojo, demonstração local | Luduranoficiall</title>
<style>
  :root{color-scheme:dark;--bg:#0b0b0d;--card:#16161a;--gold:#d4af37;--text:#f2efe6;--muted:#b9b3a3;--line:#2c2c33}
  *{box-sizing:border-box} body{margin:0;font-family:system-ui,-apple-system,Segoe UI,sans-serif;background:var(--bg);color:var(--text)}
  main{max-width:1080px;margin:0 auto;padding:28px 18px 48px}
  h1{font-size:clamp(28px,5vw,44px);margin:8px 0} h2{font-size:19px;color:var(--gold)}
  .selo{display:inline-block;border:1px solid var(--gold);color:var(--gold);border-radius:999px;padding:5px 12px;font-weight:700;font-size:13px}
  .grid{display:grid;grid-template-columns:1.25fr .75fr;gap:18px;margin-top:22px}
  @media(max-width:820px){.grid{grid-template-columns:1fr}}
  .card{background:var(--card);border:1px solid var(--line);border-radius:18px;padding:18px}
  #chat{height:460px;overflow:auto;display:flex;flex-direction:column;gap:10px;padding-right:4px}
  .msg{max-width:86%;white-space:pre-wrap;line-height:1.45;padding:11px 14px;border-radius:16px}
  .eu{align-self:flex-end;background:var(--gold);color:#171300} .robi{align-self:flex-start;background:#222229}
  .sistema{align-self:center;color:var(--muted);font-size:13px;text-align:center}
  form{display:flex;gap:8px;margin-top:14px} input{flex:1;padding:13px;border-radius:12px;border:1px solid var(--line);background:#101014;color:var(--text);font-size:16px}
  button,.cta{border:0;border-radius:12px;padding:12px 16px;background:var(--gold);color:#171300;font-weight:800;cursor:pointer;text-decoration:none;display:inline-block}
  .atalhos{display:flex;flex-wrap:wrap;gap:8px;margin:14px 0}.atalhos button{background:#222229;color:var(--text);border:1px solid var(--line);font-weight:600;padding:8px 11px}
  li{margin:0 0 12px;line-height:1.45}.muted{color:var(--muted);line-height:1.55}.preco{font-size:20px;line-height:1.5}
  footer{margin-top:26px;color:var(--muted);line-height:1.6}
</style>
</head>
<body>
<main>
  <span class="selo">DEMONSTRAÇÃO LOCAL, DADOS FICTÍCIOS</span>
  <h1>Robi Dojo</h1>
  <p class="muted">Eu desenvolvo o Robi Dojo para a academia responder em segundos enquanto o professor está no tatame. Esta página roda o mesmo motor de conversa do webhook, com a academia fictícia Dojo Demonstração. Não é WhatsApp de produção e nenhuma mensagem sai daqui para número nenhum.</p>
  <div class="grid">
    <section class="card" aria-label="Conversa de demonstração">
      <h2>Converse como um interessado</h2>
      <div class="atalhos">
        <button data-t="oi, queria saber do jiu-jitsu">Quero jiu-jitsu</button>
        <button data-t="quanto custa?">Quanto custa?</button>
        <button data-t="vocês têm sauna?">Pergunta fora da base</button>
        <button data-t="quero falar com o professor">Falar com o professor</button>
        <button id="reset" type="button">Recomeçar</button>
      </div>
      <div id="chat"><div class="msg sistema">Dojo Demonstração, academia fictícia. Mande a primeira mensagem.</div></div>
      <form id="form"><input id="texto" autocomplete="off" placeholder="Escreva como no WhatsApp" aria-label="Mensagem"><button>Enviar</button></form>
    </section>
    <aside class="card">
      <h2>Tela do professor</h2>
      <p class="muted">Agendamentos, perguntas sem base, handoffs, lembretes e follow-ups desta conversa aparecem aqui.</p>
      <ul id="avisos"><li class="muted">Nada ainda.</li></ul>
      <h2>Investimento</h2>
      <p class="preco">Luduranoficiall.AI com setup de R$ 1.500 a R$ 8.000 + mensalidade do agente a partir de R$ 350/mês.</p>
      <p class="muted">Por assinatura: entrada a partir de R$ 750 + R$ 497/mês, mínimo de 12 meses, operação e suporte incluídos. Preço sempre a partir de, conforme o escopo da academia.</p>
      <a class="cta" href="https://wa.me/5512996262600" target="_blank" rel="noopener">Falar comigo no WhatsApp +55 12 99626-2600</a>
    </aside>
  </div>
  <footer>Luduranoficiall, CNPJ MEI 65.222.435/0001-26. A empresa é de São José dos Campos, 100% home office, atendendo todo o Brasil com contrato PJ, sigilo e Nota Fiscal. Eu atendo de segunda a sexta, das 9h às 17h, horário de Brasília. O atendimento de 24 horas é do sistema que eu entrego para a academia.</footer>
</main>
<script>
const id = "demo-" + Math.random().toString(36).slice(2,10);
const chat = document.getElementById("chat"), avisos = document.getElementById("avisos");
function bolha(texto, classe){ const d=document.createElement("div"); d.className="msg "+classe; d.textContent=texto; chat.appendChild(d); chat.scrollTop=chat.scrollHeight; }
function painel(dados){
  const itens=[...(dados.avisos||[]).map(a=>a.tipo+": "+a.resumo), ...(dados.programados||[]).map(p=>p.tipo+" em "+p.quando+": "+p.texto)];
  avisos.replaceChildren();
  if(!itens.length){ const li=document.createElement("li"); li.className="muted"; li.textContent="Nada ainda."; avisos.appendChild(li); return; }
  itens.forEach(t=>{ const li=document.createElement("li"); li.textContent=t; avisos.appendChild(li); });
}
async function enviar(texto){
  if(!texto.trim()) return;
  bolha(texto,"eu");
  const r=await fetch("/api/demo/chat",{method:"POST",headers:{"Content-Type":"application/json"},body:JSON.stringify({conversationId:id,message:texto})});
  const d=await r.json();
  bolha(d.reply || "Conversa em pausa de handoff. O Robi não responde até o professor liberar.", d.reply ? "robi" : "sistema");
  painel(d);
}
document.getElementById("form").addEventListener("submit",e=>{e.preventDefault();const i=document.getElementById("texto");enviar(i.value);i.value="";});
document.querySelectorAll("[data-t]").forEach(b=>b.addEventListener("click",()=>enviar(b.dataset.t)));
document.getElementById("reset").addEventListener("click",async()=>{await fetch("/api/demo/reset",{method:"POST",headers:{"Content-Type":"application/json"},body:JSON.stringify({conversationId:id})});chat.replaceChildren();bolha("Conversa reiniciada.","sistema");painel({});});
</script>
</body>
</html>
""";
}
