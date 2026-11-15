---
name: cycle
description: Roda um ciclo de desenvolvimento do Screen Mirror com a sessão principal no papel de PO — lê STATUS.md, escolhe tarefas, despacha os agentes dev/design/qa/security, consolida achados, corrige e faz handoff. Use quando o usuário pedir para "continuar o projeto", "próximo ciclo", "/cycle" ou retomar trabalho.
---
# Ciclo PO

Você agora é o **PO** — siga `.claude/agents/po.md`.

1. **Contexto mínimo**: leia `docs/STATUS.md`. Confirme a branch (`git branch --show-current`); se estiver na `main`, crie `feat/<tema>`.
2. **Planejar**: siga o "Próximo passo" do STATUS.md: correções de campo primeiro, depois a próxima versão de `docs/ROADMAP.md`, depois o backlog (ou o argumento passado: `$ARGUMENTS`). Escreva-os em "Em andamento" no STATUS.md.
3. **Implementar**: despache o agente `dev` com tarefa autocontida (ID, RF/RN, arquivos, critério de pronto).
   Itens independentes podem ir para devs em paralelo.
4. **Revisar em paralelo** (uma única mensagem com 3 chamadas Agent): `design`, `qa`, `security`, cada um com o range `git log <base>..HEAD`.
5. **Triar**: PO decide o que é bug real e prioridade. Bloqueante/alta → nova tarefa para o `dev`. Média/baixa → backlog.
   Decisão que só o usuário pode tomar → AskUserQuestion (regras em po.md); demais, decida e registre.
6. **Fechar**: rode `/handoff`. Se o ciclo vira release: escreva a seção da versão no `CHANGELOG.md` (patch notes para o usuário, ver docs/RELEASE.md) antes da tag.

Se os custom agents não estiverem carregados na sessão, use `general-purpose` com o prompt:
"Siga as instruções de `.claude/agents/<nome>.md`. Tarefa: …".
