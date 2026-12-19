# Dark Studio — estado verificado e próxima entrega

Consulte também a [política permanente do repositório](../AGENTS.md). As seções de auditoria e privacidade abaixo preservam o histórico anterior à integração musical.

## v0.9c — ordenação de fotos do Pixabay

- As duas branches `main` locais já incluem a v0.9b. A implementação da v0.9c está na API em `feature/pixabay-image-ranking`. O frontend e o contrato REST permanecem iguais.
- `PixabayRanking` compara palavras inteiras das tags com o termo pesquisado e desempata pela área preservada em 9:16. `PixabayMediaProvider` aplica a ordem dentro de cada resposta na geração, nas alternativas e na validação da seleção em cache. A revisão limita a lista a quatro IDs distintos. A classificação dispensa consultas adicionais.
- `mvn.cmd -o test` passou nos 22 testes com Java 21. `PixabayChoiceTest` usou cache sintético para verificar ordenação, limite, seleção, créditos e exclusão de fotos já usadas. Sem fornecedores reais, novo render ou avaliação visual nesta etapa.

## v0.9b — revisão e troca de uma imagem por versão

- API em `feature/scene-image-revisions`. `SceneController` e `SceneRevisionService` consultam cenas em disco, recebem imagens locais ou escolhas do Pixabay e criam uma cópia independente. `VideoService` reaproveita a fila e o reprocessamento. `MusicLibrary` respeita a ausência de trilha. `PixabayMediaProvider` valida a escolha no cache e fornece o crédito. Os limites de envio estão em `application.properties` e o contrato está no README.
- Frontend em `feature/scene-image-review`. `SceneReview.tsx` e `sceneApi.ts` integram miniaturas, comparação, importação, busca explícita e confirmação. `App.tsx`, `GenerationStatus.tsx`, `generation.ts`, `videoApi.ts` e `index.css` integram o acompanhamento e o histórico. Cada versão consome espaço adicional.
- `mvn.cmd -o test` passou nos 21 testes, incluindo `VideoReprocessTest` e `PixabayChoiceTest`. `npm.cmd test` passou nos 23 testes, incluindo `sceneApi.test.ts`. `npm.cmd run lint` e `npm.cmd run build` passaram. O Vite manteve o aviso de tamanho do pacote inicial, cerca de 945 kB minificados.
- No navegador, a consulta após reinício permitiu abrir as oito cenas. A sessão de automação expirou na escolha do arquivo. O envio multipart e o acompanhamento foram validados diretamente pelo proxy do Vite até `COMPLETED`. Permanece pendente confirmar o envio completo pelo navegador. Os testes usaram recursos locais e dados simulados, sem consultas reais a fornecedores ou gasto de créditos.
- Na cópia isolada da v0.9a, somente a imagem e o crédito da cena 7 mudaram entre os recursos comparados. A ilustração em sépia é uma proposta para avaliação. FFprobe confirmou 1.812 quadros H.264 em 1080 × 1920 a 30 fps e AAC estéreo a 44,1 kHz, ambos com 60,4 s. O hash do áudio AAC coincidiu com a v0.9a. Foi conferido um quadro aos 48 s. A prévia com sufixo `-v09b`, a ilustração e os créditos estão em `storage/acceptance/`, fora do Git e do histórico normal da aplicação.

## Proteção da main no GitHub

Nos repositórios da API e do frontend, o GitHub confirmou regras ativas apenas para `refs/heads/main`. As regras exigem pull request, restringem atualizações e bloqueiam exclusão e force-push. A única exceção pertence à conta proprietária e vale somente via pull request. O merge manual pelo proprietário é a autorização. Não se exige uma segunda revisão formal, inclusive em PRs de autoria do proprietário. O merge automático estava desativado em ambos.

A verificação consultou as regras efetivas da branch e a lista de exceções na API do GitHub. Não houve push ou merge de teste. Commits locais e branches de trabalho continuam permitidos. Ferramentas autenticadas como o proprietário podem exercer as permissões dessa conta. O merge deve ficar a cargo do proprietário.

## v0.9a — transições sincronizadas após o primeiro aceite

O usuário aprovou a relação de volume entre voz e música e apontou a imagem da cena 7 como principal ressalva. A etapa preservou todas as imagens e o áudio para comparar apenas as transições.

- Na API, branch `feature/cinematic-scene-transitions`, `VideoScriptRequest` valida os dois campos opcionais de entrada, `SceneTimeline` resolve o modo automático e limita a duração em quadros. `VideoRenderer` estende as imagens em torno das fronteiras originais, combina cortes e `xfade` e aplica ASS depois da composição. Roteiros sem transições continuam usando a concatenação anterior. O README da API descreve os padrões e limites. Os endpoints e a mixagem foram preservados.
- No frontend, branch `feature/scene-transition-settings`, `src/script.ts`, `src/App.tsx` e `src/index.css` integram validação, seletores, atualização do JSON e revisão textual. As configurações valem para o roteiro em edição. O histórico continua usando o roteiro salvo na API.
- `mvn.cmd -o test` passou nos 19 testes. `VideoValidationTest` cobre HTTP 400 antes dos fornecedores. `SceneTransitionTest` cobre cortes, durações, modo automático, cenas curtas e um render sintético com conferência do quadro de fusão. `VideoReprocessTest` copia também a trilha e os créditos disponíveis na amostra local.
- `npm.cmd test` passou nos 20 testes, incluindo os novos casos de `tests/script.test.ts`. `npm.cmd run lint` passou e `npm.cmd run build` manteve o aviso de tamanho do pacote inicial, cerca de 937 kB minificados. No navegador, foram verificados os seletores, o JSON, a revisão, a remoção da duração ao voltar ao corte e o layout em 375 × 812.
- Um teste adicional com `DARK_STUDIO_TEST_WORKSPACE` apontando para uma cópia isolada do aceite usou, em ordem, fusão, corte, dissolução, preto, fusão, dissolução e preto. O FFprobe confirmou 1.812 quadros a 30 fps, 1080 × 1920, H.264 e AAC estéreo com 60,4 s em ambos os fluxos. O áudio AAC, a narração, a música e o ASS coincidiram por hash com os originais. Foram inspecionados quadros das sete passagens e do final. O JSON foi validado pelo frontend. A comparação usa a saída original da aplicação, anterior ao ajuste externo para um minuto exato.
- A nova prévia e seu JSON estão em `storage/acceptance/` com sufixo `-v09a`, fora do Git. Nenhum original foi sobrescrito. Não houve chamadas a fornecedores, geração paga ou novas dependências. A revisão humana do resultado continua pendente.

## v1.0 — primeiro teste de aceite com fornecedores reais

Na branch `test/mvp-acceptance` da API, com o frontend na `main`, foi realizada uma única geração autorizada pela interface. O roteiro inédito de oito cenas em português passou pelo validador com 738 caracteres de narração. A importação do JSON, a revisão, a confirmação, o acompanhamento, a abertura do player e o evento de download foram verificados. Não houve repetição do POST de geração nem alteração no código da aplicação.

- O Pixabay forneceu oito imagens com hashes distintos. A ElevenLabs gerou a narração e o alinhamento original correspondeu ao texto enviado. Foram encontrados o arquivo ASS, a música local e os créditos de imagens e trilha.
- O FFprobe confirmou 1.812 quadros, 1080 × 1920 a 30 fps, H.264 yuv420p e AAC estéreo a 44.100 Hz. Os fluxos começam em zero e duram 60,4 segundos. Foi preservada uma cópia idêntica ao original. Uma segunda exportação local com FFmpeg ajustou o ritmo de áudio e vídeo em cerca de 0,67% para 60 segundos e 1.800 quadros. Esse ajuste é externo à aplicação. O JSON e os dois MP4s estão em `storage/acceptance/`, fora do Git.
- A escuta integral do original e a conferência da fala final da cópia indicaram narração inteligível e desfecho completo. A inspeção de oito quadros revelou divergências entre as imagens e o texto nas cenas 3 e 7. A seleção automática ainda exige revisão humana. Os servidores temporários foram encerrados. Os testes automatizados da etapa anterior não foram repetidos neste ensaio.
- A autorização de consumo valeu apenas para esta geração. O aceite editorial e a revisão de direitos de uso antes de qualquer publicação cabem ao usuário.

## v1.0 em validação — estabilização local

Branches locais `fix/media-process-timeouts` na API e `test/mvp-validation` no frontend. A validação com recursos locais passou. O aceite humano e a integração com os fornecedores reais continuam pendentes.

- `MediaProcess`, `MediaProbe` e `VideoRenderer` limitam a espera a 30 segundos por consulta de duração e 15 minutos por render. Ao exceder o prazo ou interromper a espera, o código solicita encerramento forçado e aguarda até cinco segundos pela saída. A leitura do FFprobe usa um arquivo temporário removido ao final. Esses prazos são escolhas iniciais por subprocesso, sem limite global por job.
- `VideoService`, os provedores e o motor passaram a omitir caminhos, IDs, termos de pesquisa e detalhes brutos de exceções nos registros alterados. As etapas, categorias de erro e códigos de saída ajudam no diagnóstico. O contrato HTTP foi preservado.
- `MediaProcessTest` cobre saída bloqueada e interrupção. `VideoValidationTest` cobre fila cheia, conflitos e liberação após falha. `VideoReprocessTest` verifica geração com fornecedores simulados, reprocessamento sem repetir fornecedores e preservação do MP4 diante de áudio inválido. Os testes de contexto usam `application-test.properties` com valores fictícios. `tests/generation.test.ts` no frontend cobre respostas atrasadas e nova confirmação após 429. Os READMEs registram a execução.

### Evidências e limites

- Java 21 e Spring Boot 3.5.16, com FFmpeg e FFprobe 9.1. `mvn.cmd -o test` passou nos 14 testes sem credenciais reais. O teste de prazo usa uma espera curta no mesmo mecanismo de produção.
- Node.js 26.13.0 e npm 11.20.0. `npm.cmd test` passou nos 18 testes. `npm.cmd run lint` passou sem avisos e `npm.cmd run build` passou com aviso de pacote inicial de cerca de 935 kB minificados, 301 kB com gzip. A instalação isolada com `npm.cmd ci --offline --no-audit --no-fund` precisou de acesso ao cache local após ENOTCACHED. A reinstalação de 130 pacotes e o build na cópia passaram.
- Um ensaio temporário em loopback usou o validador, o fluxo de confirmação e o cliente TypeScript no Node, o proxy Vite e o Spring com fornecedores locais que copiaram insumos de três cenas. A confirmação dupla resultou em um POST de geração. A geração e o reprocessamento chegaram a COMPLETED com uma chamada por fornecedor no total. Os dois downloads integrais e os intervalos de bytes solicitados coincidiram com os MP4s gerados. Os originais foram preservados. O ensaio não abriu o navegador novamente. A validação visual da interface está registrada na v0.8c.
- FFprobe confirmou 607 quadros, 1080 × 1920, 30 fps, H.264 yuv420p e AAC estéreo a 44.100 Hz. Ambos os fluxos iniciam em zero e duram 20,233 s. A inspeção de cinco quadros e a escuta da faixa completa indicaram legendas legíveis e voz inteligível com música. A cópia para revisão humana em `target/dark-studio-mvp-review.mp4` é temporária e pode ser removida pela limpeza do build.
- Nenhum crédito consumido. A instalação do backend sem cache, a qualidade de novos resultados de busca e a geração de nova voz por serviços externos não foram testadas. Os jobs continuam em memória e o histórico depende do navegador.

## v0.8c implementada em 18/12/2026

Na API, branch `feature/video-playback-support`, o endpoint de arquivo existente atende à reprodução e ao download. O teste `VideoReprocessTest` passou a usar MockMvc para verificar consulta inicial 404, recuperação pelo POST de render com 202 e Location, download integral com anexo e HTTP 206 com intervalo e bytes conferidos. O contrato e o código de produção da API permaneceram intactos.

No frontend, branch `feature/video-review-and-history`, `src/videoApi.ts` e `src/generation.ts` consultam IDs conhecidos e enviam o POST de reprocessamento sem corpo, sem repetição automática. O acompanhamento continua sequencial. `src/App.tsx`, `src/HistoryDialog.tsx` e `src/history.ts` guardam somente ID e título no localStorage após resposta válida. O histórico permite remover uma entrada sem apagar arquivos e consultar um UUID manualmente. Sem acesso ao armazenamento, o histórico funciona na aba atual.

`src/GenerationStatus.tsx` e `src/index.css` exibem o player vertical e o download após conclusão. Reprocessar exige confirmação de substituição do MP4 e usa os recursos salvos, inclusive após GET 404. O editor atual não altera o roteiro salvo na API. O README do frontend registra o fluxo.

### Verificações da v0.8c

- `mvn.cmd -o test` passou em 10 testes com Java 21 e configuração fictícia. O teste de reprocessamento verifica que os fornecedores simulados não recebem chamadas.
- `npm.cmd test` passou em 16 testes. `tests/generation.test.ts` cobre recuperação, bloqueio de duplicidade, erros de render, retomada por GET, filtragem do histórico e armazenamento bloqueado. `npm.cmd run lint` passou sem avisos. `npm.cmd run build` passou com aviso de pacote inicial grande, cerca de 935 kB minificados e 301 kB com gzip.
- O navegador acessou o Spring por uma instância temporária do Vite. Foram usadas cópias de insumos locais em `target/review-v08c-*/`, ID sintético e configuração fictícia. Duas execuções com FFmpeg chegaram à revisão após 404 e reprocessamento confirmado. Foram verificados reprodução com som desativado, avanço para 15 segundos, mudança de cena, evento de download, persistência após recarregar, retomada durante processamento, remoção do registro e layout em 375 × 812. Os servidores temporários foram encerrados.
- O teste preservou os originais e não chamou fornecedores externos. A geração de um roteiro novo com fornecedores reais e a revisão auditiva final permanecem pendentes. Os estados no servidor são voláteis e o histórico depende do navegador e da origem. O servidor não lista produções. IDs consultados manualmente recebem título abreviado.

## v0.8b implementada em 16/12/2026

O frontend envia o roteiro após confirmação e acompanha o estado retornado pela API. Não houve mudança de endpoints, dependências ou motor de renderização. Os registros das versões anteriores descrevem a situação de cada época.

### Backend — `fix/video-request-validation`

- `VideoScriptRequest.narrationText()` aplica `strip()` em cada narração e junta as cenas com um espaço. `VideoService` verifica o tamanho antes de criar o job e `ElevenLabsNarrationProvider` usa o mesmo texto. Acima do limite configurado de 2.000 caracteres, a API responde 400 sem consultar fornecedores.
- No reprocessamento, `VideoService` lê o roteiro salvo e confere as imagens numeradas antes de alterar o job. Imagem ausente, roteiro ilegível ou lista de cenas ausente ou vazia resultam em 409. A ausência do diretório continua retornando 404. A renderização confere as imagens novamente. Arquivos presentes mas corrompidos ainda podem falhar no processamento.
- `VideoValidationTest` usa MockMvc, serviço real, pasta temporária e fornecedores simulados. Cobriu 2.001 caracteres com rejeição, 2.000 com aceitação e consulta após falha simulada, e imagem intermediária ausente sem registrar job. `VideoReprocessTest` foi adaptado ao limite no construtor.

### Frontend — `feature/video-production-dashboard`

- Em `../dark-studio-frontend/`, `vite.config.ts` encaminha `/api` para `http://127.0.0.1:8080`. `src/videoApi.ts` valida o contrato de POST e GET, trata 400, 404, 409, 429, respostas inesperadas e desconexões sem exibir corpos de erro. O prazo de cada requisição é 15 segundos.
- `src/App.tsx` preserva a revisão e o download do JSON. Antes do POST, o diálogo exibe o título, a contagem de caracteres e o aviso sobre créditos da ElevenLabs. `src/generation.ts` consome a confirmação uma única vez, aguarda dois segundos após cada resposta não terminal e cancela temporizador e requisição ao desmontar. Não repete POST automaticamente.
- `src/GenerationStatus.tsx` e `src/index.css` exibem fila, processamento, conclusão, falha do job ou problema de comunicação. Se um GET falhar, a retomada consulta apenas o mesmo job. Se o POST perder a resposta, não há garantia de que a geração não começou. Verificar o servidor antes de enviar novamente. O bloqueio vale para a instância atual da tela, sem idempotência entre abas ou após recarregar.
- `tests/generation.test.ts` cobre confirmação, duplicidade, transições, parada, cancelamento, respostas inválidas e falhas HTTP ou de conexão. O README registra como executar e usar a interface.

### Verificações da v0.8b

- `mvn.cmd -o test` passou nos 10 testes com Java 21 e dados fictícios. O ambiente restrito inicialmente bloqueou o cache do Maven. Com acesso local, a execução offline passou sem falhas nem testes ignorados.
- `npm.cmd test` passou nos 12 testes. `npm.cmd run lint` e `npm.cmd run build` passaram. O Vite manteve o aviso sobre o tamanho do JavaScript inicial, aproximadamente 866 kB minificados e 280 kB com gzip.
- No navegador, uma instância temporária do Vite usou um servidor HTTP simulado em loopback. O fluxo incluiu cancelamento antes do envio, confirmação, fila, erro 503, retomada por GET, processamento e conclusão simulada. Foram observados um POST e três GETs nesse fluxo. A tela de recuperação foi conferida em 375 × 812 após ajuste de rolagem.
- O contrato Spring foi testado com MockMvc e o navegador com API simulada, separadamente. Não houve geração paga nem chamadas reais aos fornecedores. A integração ponta a ponta com o Spring em execução e fornecedores reais permanece sem validação. A aba mantém o acompanhamento apenas em memória. Fechá-la não cancela o job no servidor.

## v0.8a iniciada em 15/12/2026

O projeto Vite fica em `../dark-studio-frontend/`, pasta irmã da API por decisão do usuário. O Git da API não versiona a pasta irmã. O backend permaneceu sem alterações funcionais. Consulte o README do frontend no workspace para os comandos locais.

- React 19, TypeScript, Material UI e CodeMirror compõem a tela Novo vídeo. A tela permite importar, editar, validar e baixar um roteiro JSON com prévia textual das cenas. As ilustrações locais representam apenas o exemplo. O conteúdo editado permanece na memória da página até o download.
- O validador em `src/script.ts` segue o DTO e conta as narrações concatenadas com espaço, até 2.000 caracteres. A validação antecipada no servidor continua pendente.
- Com Node.js 26.13.0, `npm test` passou em cinco testes, `npm run lint` passou e `npm run build` gerou o pacote de produção. O build avisou sobre o tamanho do JavaScript inicial, cerca de 861 kB minificados e 278 kB com gzip. A primeira compilação falhou no caminho da fonte, corrigido para o arquivo WOFF2 local.
- O navegador exibiu a tela em desktop e em 375 × 812. Foram verificados o diálogo de revisão, a confirmação de limpeza, o bloqueio de roteiro vazio e a restauração do exemplo. A execução não chamou a API de geração nem os fornecedores. Importação e download de arquivos não foram testados de ponta a ponta.
- A revisão atual permite baixar o JSON. Na v0.8b, implementar confirmação explícita de custo antes do POST, proxy local, cliente tipado, controle de duplicidade e polling cancelável. Na v0.8c, implementar player, download de vídeo, reprocessamento e histórico local.

## v0.7 implementada e validada localmente em 15/12/2026

Na branch `feature/intelligent-background-music`, a geração e o reprocessamento passam pelo mesmo caminho em `VideoService.renderSaved`. O contrato REST e os fornecedores foram preservados. Nenhuma nova dependência foi adicionada.

- `service/MusicLibrary.java` lê `assets/audio/music/<mood>/`. Cada MP3 precisa de um JSON de mesmo nome com `title`, `author`, `sourceUrl` HTTP(S) e `license`. A seleção parte do hash do UUID sobre os nomes ordenados e percorre os candidatos até encontrar metadados válidos e áudio decodificável. A verificação local com FFmpeg tem limite de 30 segundos por candidato.
- `service/VideoService.java` usa primeiro o par válido em `storage/videos/<uuid>/music/<mood>/background.mp3` e `credits.json`. Sem uma cópia válida, inclusive em projetos antigos, o serviço consulta a categoria atual. A antiga trilha global deixou de ser usada. Sem faixa válida, o render usa apenas narração. Nesse caso, adicionar músicas à biblioteca pode mudar um reprocessamento futuro.
- `engine/AudioMixFilter.java` e `engine/VideoRenderer.java` aplicam voz a 0,9 e música em loop a 0,18, estéreo a 44,1 kHz, fades de até 0,6 e 1,5 s e compressão RMS acionada pela voz. O limiar é 0,035, a razão é 6, o ataque é 15 ms e a recuperação é 350 ms. A mixagem usa `normalize=0`, limitador a 0,95 com compensação de latência e duração determinada pelos quadros do vídeo.

### Verificações desta entrega

- `mvn.cmd -o test` com Java 21, credenciais fictícias e FFmpeg/FFprobe no PATH passou nos sete testes, sem falhas ou testes ignorados. A primeira tentativa precisou de acesso ao cache Maven local. Os dois testes de contexto existentes foram preservados.
- `MusicLibraryTest` cobre ordem, UUID, reutilização sem a biblioteca original, categorias vazias ou ausentes, créditos inválidos e MP3 corrompido. `AudioMixFilterTest` mede o sinal produzido pelo FFmpeg durante voz e pausa, fades, vídeo curto e narração isolada. `VideoReprocessTest` renderiza um exemplo sintético sem música com mocks e verifica ausência de chamadas aos dois fornecedores.
- Para testar um vídeo local com faixa disponível, defina `DARK_STUDIO_TEST_WORKSPACE` apenas na sessão de teste apontando para `storage/videos/<uuid>` e execute `mvn.cmd -o test '-Dtest=VideoReprocessTest'`. O teste copia os insumos para `target/review-*/` e usa um novo UUID. Remova a variável para voltar ao exemplo sintético.
- Essa execução adicional passou com três cenas e música. FFprobe confirmou 607 quadros, H.264 yuv420p, 1080 × 1920 a 30 fps e AAC estéreo a 44.100 Hz. Os dois fluxos iniciam em zero e duram 20,233 s. O ASS regenerado foi idêntico ao original. Foram inspecionados três quadros e o áudio completo. A prévia local em `target/dark-studio-v07.mp4` é temporária e pode ser removida pela limpeza do build.
- As dez faixas locais, duas por categoria, passaram pela decodificação com FFmpeg e pela conferência básica de campos. A origem e as licenças não foram verificadas externamente. Não houve chamadas a APIs externas, consumo de créditos nem substituição do vídeo original.

### Pendências atuais

Validar o limite agregado da narração antes da fila e definir o retorno para imagens ausentes antes da integração da interface. Continuam pendentes os testes HTTP, os prazos máximos gerais do render e do FFprobe, a revisão humana final e a validação do player com Range. O frontend v0.8a é a próxima entrega de produto.

## Auditoria inicial de 08/12/2026

## Escopo e Git

- A raiz do repositório é `.`. Na organização do workspace original, ela corresponde a `dark-studio-api/`. Os caminhos de projeto abaixo são relativos à raiz do repositório.
- Branch encontrada e preservada: `feature/intelligent-background-music`.
- Na auditoria, `git diff main --stat` não mostrou diferenças em relação à `main` local.
- Árvore de trabalho inicialmente limpa. Não foram feitos checkout, commit, merge, push nem mudanças no código de produção nesta auditoria.
- O workspace original tem instruções adicionais no diretório pai. A política em `AGENTS.md` acompanha o repositório.
- Não há frontend, package.json, coleção Bruno versionada, README de operação ou suíte funcional no repositório inspecionado.

## Estrutura e dependências reais

- `pom.xml`: Java 21, Spring Boot 3.5.16, artefato ainda em `0.5.0-SNAPSHOT`; Web, Validation e Starter Test.
- `controller/`: quatro endpoints de vídeo; `dto/`: request e enums; `model/`: job imutável; status em `enumeration/`, não em `model/`.
- `service/VideoService`: fila limitada, orquestração, estado em memória e reprocessamento local.
- `integration/`: interfaces de mídia/narração, Pixabay e ElevenLabs via RestClient.
- `engine/`: FFprobe, timeline, legendas ASS e FFmpeg.
- `src/test/`: dois testes `contextLoads` em pacotes distintos, sem testes de comportamento.
- `assets/`, `storage/` e `target/` são locais/ignorados. Assets e vídeos existentes não foram alterados.
- API vinculada a `127.0.0.1:8080`. Credenciais vêm de variáveis de ambiente.
- O wrapper usa Maven 3.10.2. Confirme o JDK 21 com `./mvnw -v` ou `.\mvnw.cmd -v`. O Java do PATH pode diferir daquele selecionado por `JAVA_HOME`.
- Node e npm estavam disponíveis na auditoria. Validar compatibilidade ao escolher as versões do frontend e registrar o lockfile.

## Comparação com o histórico

### v0.1–v0.6: implementadas no código, cobertura insuficiente

Encontrados: render vertical 1080x1920/30 fps, zoom/static, jobs assíncronos, cache de buscas Pixabay por 24 horas, cache de imagens, preferência por vertical com fallback, exclusão de IDs duplicados por vídeo e créditos das imagens. A narração usa timestamps, MP3 Base64, alinhamento original e normalizado, timeouts HTTP e não tem retry pago automático.

A timeline confere texto e timestamps, calcula fronteiras por cena em frames e fecha na duração do áudio. As legendas ASS usam grupos de palavras, realce amarelo, proteção de caracteres de controle e o layout descrito no AGENTS.md. O render usa caminhos absolutos, filtro ASS depois do concat e diretório de trabalho da legenda. Gera MP4 temporário, confere duração antes da substituição e limpa o temporário.

`renderSaved` só lê recursos locais; `reprocess` pode recriar o job a partir do workspace após reinício. Isso não restaura automaticamente a consulta/download de todos os vídeos.

### Lacunas da v0.7 na auditoria inicial, resolvidas em 15/12/2026

- `MusicLibrary` e `AudioMixFilter` não existem.
- `musicMood` é obrigatório no DTO, mas não é usado para escolher música.
- `VideoService` usa apenas `assets/audio/background.mp3`, opcional.
- O mixer atual tem ganho de voz 0.9, música 0.12, loop, fade-out de até 2 s, amix sem normalização e limiter. Não há sidechaincompress, fade-in, resample explícito nem compensação `latency=1`.
- Não há seleção determinística por UUID, validação de metadados musicais nem cópia/reutilização da trilha no workspace. Trocar a trilha global muda um reprocessamento antigo.
- As cinco pastas de mood existem localmente. `mysterious` contém duas faixas MP3 com JSON contendo title/author/sourceUrl/license e dois arquivos de licença. As outras categorias não têm faixas. Certificados não foram interpretados nem verificados juridicamente.
- Os recursos preparados não são evidência de integração da funcionalidade.

### v0.8 e v1.0

Frontend ainda não iniciado. Validação ponta a ponta do MVP permanece pendente. Nesta etapa foi preparado o plano, sem iniciar uma implementação ampla antes de reportar a divergência da v0.7.

## Qualidade e pendências priorizadas

1. **Alta — fechar v0.7 antes de anunciá-la:** implementar somente seleção local, créditos/reutilização e ducking faltantes; preservar timeline, legendas e providers existentes.
2. **Alta — cobertura funcional ausente:** os testes de contexto não verificam fila, REST, reprocessamento, timeline, legendas ou falhas HTTP. Os providers criam RestClient internamente, dificultando mocks; introduzir um ponto pequeno de injeção ao testá-los, sem redesenhar a aplicação.
3. **Média — limite agregado de narração validado tarde:** DTO aceita até dez cenas de mil caracteres; limite total de 2.000 é verificado pelo provider depois da obtenção das imagens. Uma entrada acima do limite recebe 202, usa a fila e depois falha. Validar texto concatenado com strip e espaços antes de enfileirar, retornando 400; repetir a regra no frontend como ajuda de UX.
4. **Média — conflito de recursos incompleto no reprocessamento:** a pré-checagem verifica script/áudio/alignment, mas não as imagens. Imagem ausente recebe 202 e vira FAILED, em vez do 409 esperado no resumo. JSON inválido/alinhamento inconsistente também só falham no worker. Definir e testar quais pré-condições serão síncronas.
5. **Média — processos sem prazo máximo:** FFmpeg e FFprobe aguardam sem timeout. Um processo travado pode bloquear o único worker. FFprobe lê stdout antes de waitFor, portanto um timeout apenas em waitFor não resolve toda a espera. Adicionar limites e encerramento de subprocessos em entrega pequena.
6. **Média — testes e reprocessamento dependem de configuração de fornecedores:** construtores recusam chaves vazias mesmo quando só se quer reutilizar mídia. Os testes atuais dependem do ambiente. Usar mocks/credenciais fictícias nos testes; separar a validação de credenciais da operação local pode ser melhoria posterior.
7. **Limitação aceita do MVP — jobs voláteis:** GET e download retornam 404 após reinício, mesmo com MP4 presente, até reprocessamento. Não há listagem nem percentual/etapas no contrato. Explicitar isso na interface.
8. **Baixa — manutenção:** versão do artefato defasada, dois testes de contexto redundantes, método `isImage` não utilizado no renderer e excesso de linhas em branco. Não justificam reescrita do motor.

Pontos positivos: responsabilidades identificáveis, fila limitada com rollback em rejeição, records imutáveis, Bean Validation, armazenamento por UUID, bind local, mensagens de erro de fornecedores sem corpo/chave e substituição do MP4 somente após validação de duração. A validação atual do render não equivale a inspeção visual/sonora nem a teste completo de codecs.

## Contrato confirmado para o frontend

- POST `/api/videos`: 202, Location e `{id,status,error}`; validação estrutural e idioma pt-BR; fila cheia 429.
- GET `/api/videos/{id}`: job ou 404.
- GET `/api/videos/{id}/file`: recurso video/mp4 com Content-Disposition attachment; 409 se job não concluído e 404 se desconhecido/arquivo ausente.
- POST `/api/videos/{id}/render`: sem body; 202 e Location; 404 workspace ausente, 409 job ocupado ou parte dos recursos obrigatórios ausente, 429 fila cheia.
- Status: PENDING, PROCESSING, COMPLETED, FAILED. Error é nullable. Não há endpoint de listagem.
- Title obrigatório até 200; language obrigatório até 20 e restrito a pt-BR pelo serviço; description opcional até 2.000; hashtags opcional até 15 itens não brancos.
- MusicMood obrigatório: MYSTERIOUS, CINEMATIC, INSPIRATIONAL, DRAMATIC, CALM.
- Scenes obrigatórias, 1–10, sem itens null; narration não branca até 1.000; mediaKeywords 1–5, itens não brancos até 100; effect obrigatório ZOOM_IN, ZOOM_OUT ou STATIC.
- Não assumir um DTO uniforme de erro: não há ControllerAdvice próprio. O cliente deve tolerar erro JSON incompleto, texto e falha de rede.
- Range e uso do attachment no player ainda precisam de teste HTTP/navegador; o retorno FileSystemResource por si só não justifica criar outro endpoint.

## Preparação da v0.8

O frontend fica em `../dark-studio-frontend/`, com React, TypeScript, Material UI e Vite. Executar Maven na raiz da API. Na integração, configurar o proxy de desenvolvimento de `/api` para `http://127.0.0.1:8080`.

1. **v0.8a — formulário:** shell responsivo escuro, editor JSON, exemplo real, validação dos limites acima e preview textual das cenas. Resumo do número de caracteres e confirmação explícita antes de POST que consome narração. Sem imagens/mock jobs apresentados como produções reais.
2. **v0.8b — integração:** cliente fetch tipado, trava imediata para impedir submissões simultâneas, sem retry automático de POST. Polling sequencial com AbortController, limpeza ao desmontar e parada em COMPLETED/FAILED; distinguir falha de rede de falha de job. Não inventar progresso percentual.
3. **v0.8c — revisão:** player vertical, download e reprocessamento local; histórico de IDs/títulos no localStorage com indicação de indisponibilidade após reinício. Reprocessar um ID salvo deve continuar possível mesmo após GET 404; não gerar nova narração como recuperação automática.
4. **Aceite:** testes de validação e HTTP com mocks (incluindo 400/404/409/429 e erro de rede), controle de duplicidade, polling/desmontagem, vídeo já salvo, seek/Range e revisão humana. Nenhum teste chama fornecedor pago.

Antes da v0.8: concluir v0.7 e seus testes, antecipar validação do limite agregado e deixar claro o comportamento de recursos ausentes. Não bloquear o MVP por banco de dados, autenticação, filas distribuídas ou persistência completa de jobs.

## Entregas e Git sugeridos

- Auditoria (esta etapa): branch atual preservada; commit sugerido `docs: record backend audit and frontend readiness`; PR sugerido: `Document verified backend state and v0.8 plan`. Descrição: registrar a base v0.6 encontrada, lacunas da v0.7, validações executadas e contrato/plano do frontend, sem alterar produção.
- Fechamento v0.7: branch `feature/intelligent-background-music`; commit sugerido `feat: add mood-based music selection and audio ducking`; PR: integrar biblioteca local determinística e mix com ducking, reutilizando assets e cobrindo cenários com/sem música e reprocessamento sem providers.
- Frontend: branch `feature/video-production-dashboard`; commits pequenos para formulário, integração e revisão; PR: `feat: add local video production dashboard`. Descrição: roteiro JSON validado, confirmação de geração, acompanhamento real, player/download/reprocessamento e histórico local com limitações explícitas.

## Registro de verificações

- Leitura integral do AGENTS.md, de todos os arquivos Java de produção/testes, pom, properties, wrapper e gitignore; inventário de arquivos versionados, assets, workspaces e cache.
- Git: status limpo antes da documentação; branch/HEAD e comparação com main local conferidos. Nenhum fetch remoto realizado.
- O FFprobe confirmou H.264, 1080x1920 a 30 fps, AAC estéreo a 44.100 Hz e duração de 20,23 s em `storage/videos/<uuid>.mp4`. A pasta `storage/videos/<uuid>/` contém o roteiro, três imagens, áudio, alinhamentos e `captions.ass`. Identifique o exemplo localmente por esses recursos.
- Não houve nova geração, chamadas a Pixabay/ElevenLabs, edição dos assets nem substituição de MP4. Reprodução visual/sonora, render novo e HTTP/Range não foram executados nesta etapa.
- A execução Maven offline com Java 21 compilou 16 arquivos de produção e dois de teste. Os dois testes de inicialização passaram sem falhas, erros ou testes ignorados. A geração de vídeo ficou fora dessa verificação.
- Para reproduzir no PowerShell, configure `PIXABAY_API_KEY`, `ELEVENLABS_API_KEY` e `ELEVENLABS_VOICE_ID` com dados fictícios em uma sessão de teste isolada. Execute `.\mvnw.cmd -o test` com dependências em cache. Na auditoria, as propriedades foram substituídas por dados fictícios. O modo offline do Maven restringe a resolução de dependências. Use mocks para impedir chamadas dos testes aos fornecedores.
- A execução exigiu acesso ao cache local do Maven e aspas nos argumentos de propriedades do PowerShell. O aviso de autoanexação do agente Mockito não impediu os testes.
- A auditoria atualizou as instruções do workspace e criou `docs/PROJECT_STATUS.md`.

## Revisão de privacidade de 15/12/2026

A revisão substituiu caminhos de máquina e identificadores reais por referências relativas e marcadores. O relatório preserva os contratos, a forma de localizar recursos de teste e os resultados técnicos. A política permanente foi complementada no workspace e registrada em `AGENTS.md` na raiz do repositório para acompanhar clones independentes.

- Foram revisados os 25 arquivos rastreados, o índice, os arquivos novos, os diffs e as configurações do Spring e Maven. As credenciais e o identificador de voz em `application.properties` são referências a variáveis de ambiente com padrão vazio. O endereço de loopback e o identificador público do modelo foram mantidos.
- A busca local por padrões de segredos, dados pessoais, caminhos e logs cobriu 39 versões distintas de arquivos e mensagens dos 11 commits alcançáveis pelas referências locais. Não foram identificadas credenciais reais. A busca é heurística e não cobre referências exclusivamente remotas, objetos inacessíveis ou anexos externos.
- Há um endereço de autoria sem máscara nos metadados Git. Antes de publicar o histórico, confira a preferência de privacidade dos autores. Uma identidade de e-mail protegida para novos commits não altera os antigos. O histórico foi preservado.
- O `.gitignore` passou a cobrir variantes locais de ambiente, configurações privadas, material de chave, diagnósticos e backups. Com `git check-ignore --no-index`, 22 exemplos privados e 115 arquivos locais em `assets/`, `storage/`, `target/` e `.idea/` foram ignorados. Sete exemplos públicos permaneceram disponíveis para versionamento. `git ls-files -ci --exclude-standard` não retornou arquivos.
- O ignore depende dos nomes e diretórios. Revise manualmente exemplos de configuração e arquivos copiados para outros locais. Logs de execução podem conter identificadores, caminhos e termos de busca. Compartilhe apenas resumos sanitizados.
- Esta etapa alterou apenas documentação e regras de exclusão. Não houve testes da aplicação, chamadas externas, commit, push ou merge. A próxima etapa técnica continua sendo a verificação e o fechamento da v0.7.

## Próxima sessão

Validar a confirmação de troca pelo navegador e revisar com o usuário a cena 7, as transições e a relevância das sugestões da v0.9c. Qualquer nova geração paga requer nova autorização explícita.
