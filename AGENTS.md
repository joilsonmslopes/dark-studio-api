# Dark Studio — segurança e privacidade

Estas regras valem para todas as sessões neste repositório. Consulte também [o estado do projeto](docs/PROJECT_STATUS.md) e preserve as instruções aplicáveis do workspace.

- Trate arquivos versionáveis, exemplos, testes, mensagens de commit e PRs como públicos. Use caminhos relativos, dados sintéticos e marcadores como `<uuid>` e `<voice-id>`. Documente somente os nomes das variáveis de ambiente. Mantenha credenciais fora do Git e dos argumentos de comandos.
- Preserve os contratos técnicos. Omita dados pessoais, infraestrutura privada, identificadores reais, parâmetros de autenticação e detalhes de conta. Resuma falhas sem copiar logs, rastreamentos, requisições ou respostas. Mantenha roteiros, mídias, caches e comprovantes privados em diretórios ignorados.
- Antes de encerrar cada entrega, revise localmente os arquivos novos, as alterações preparadas e as demais alterações. Use `git status --short --untracked-files=all`, `git diff`, `git diff --cached` e `git ls-files` com saída filtrada para evitar exposição. Verifique também os exemplos permitidos pelo ignore.
- Teste os padrões com `git check-ignore -v --no-index` e confira `git ls-files -ci --exclude-standard`. O ignore não protege conteúdo já rastreado. Antes da publicação, revise histórico, mensagens e autoria. Informe o escopo e as limitações da análise.
- Em caso de exposição, suspenda o envio e informe apenas a categoria e a localização segura. Recomende revogar ou rotacionar credenciais versionadas. Não reescreva o histórico nem envie dados a terceiros sem autorização.
- Use testes locais e mocks. Não consuma créditos externos sem autorização explícita. Atualize `docs/PROJECT_STATUS.md` com resultados sanitizados ao concluir cada etapa.
