---
name: handoff
description: Salva um ponto de retomada do Screen Mirror — atualiza docs/STATUS.md (feito, em andamento, próximo passo exato, bugs/vulns abertos) e faz commit. Use ao terminar uma tarefa, antes do contexto acabar, ou quando o usuário disser "handoff", "salvar progresso", "pausar".
---
# Handoff

1. Atualize `docs/STATUS.md`:
   - **Última sessão**: data (AAAA-MM-DD), branch, último commit (`git log -1 --oneline`).
   - **Feito**: mova itens concluídos (1 linha cada, com ID).
   - **Em andamento**: o que ficou pela metade + arquivo:linha onde parou.
   - **Próximo passo**: UMA ação concreta e executável ("Implementar X em arquivo Y"), não "continuar".
   - Bugs/Vulnerabilidades abertos atualizados.
   Mantenha o arquivo < 120 linhas: resuma histórico antigo em uma linha.
2. Commit só dos arquivos alterados: `docs(status): handoff <resumo>` seguindo `/commit`.
3. Responda ao usuário em 3 linhas: o que foi feito, onde parou, como retomar (`/cycle`).
