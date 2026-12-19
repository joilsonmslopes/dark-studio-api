# Dark Studio — API local

## Seleção de fotos na v0.9c

Em cada busca, a API prioriza fotos com mais palavras distintas da consulta nas tags do Pixabay. A comparação ignora acentos e maiúsculas e exige palavras inteiras. Em empate, ganha a foto que perde menos área no recorte 9:16. Dimensões desconhecidas ficam por último nesse desempate. Se o empate persistir, vale a ordem do fornecedor.

A geração mantém a ordem de `mediaKeywords` e tenta primeiro as buscas verticais. A revisão mostra até quatro fotos verticais distintas. A classificação usa os metadados disponíveis em cada resposta, sem analisar o conteúdo visual ou alterar vídeos salvos.

## Revisão de imagens da v0.9b

Use a base `/api/videos/{id}/scenes` com a numeração iniciada em 1. A consulta funciona após reinício se o roteiro e os créditos estiverem disponíveis.

- `GET` na base lista número, narração, palavras-chave e fornecedor. `GET /{number}/image` devolve a imagem local.
- `POST /{number}/alternatives` recebe JSON com `query` de até 100 caracteres. A busca vertical retorna até quatro alternativas, excluindo IDs usados. O cache dura 24 horas.
- `POST /{number}/revisions` exige `X-Dark-Studio: revision` e `multipart/form-data`. Envie `file` com `author` opcional de até 120 caracteres ou `query` e `imageId` da busca em cache. O servidor decodifica o JPEG ou PNG local de até 8 MB e 16 megapixels e grava um JPEG sem copiar os metadados do arquivo.

A resposta 202 aponta para um novo job em `Location`. Cada troca ocupa espaço adicional em disco. O processamento reutiliza os recursos salvos e atualiza o crédito da cena. O marcador `music/no-track` mantém sem música as revisões de projetos sem trilha salva. Não há nova síntese de voz. Uma seleção expirada exige nova busca. Confira os direitos de uso das imagens antes de publicar.

Execute os comandos na raiz deste repositório. Use Java 21, Maven e FFmpeg com FFprobe no PATH. A instalação do FFmpeg precisa incluir libx264, AAC, o filtro ASS e os filtros de áudio usados pelo projeto. Confira `mvn.cmd -v`, `ffmpeg -version` e `ffprobe -version` no PowerShell. Verifique se o Maven usa o JDK indicado por `JAVA_HOME`.

## Verificação sem créditos

Execute `mvn.cmd -o test` com as dependências em cache. Em uma instalação nova, `mvn.cmd test` permite baixar dependências. Os testes de contexto usam o perfil de teste com configuração fictícia. A geração de teste usa fornecedores simulados e executa FFmpeg e FFprobe locais. O modo offline do Maven controla apenas a resolução de dependências.

Para verificar a geração e o reprocessamento sintéticos isoladamente, execute `mvn.cmd -o test '-Dtest=VideoReprocessTest'` sem definir `DARK_STUDIO_TEST_WORKSPACE`. A variante com mídia local e música está descrita em [PROJECT_STATUS.md](docs/PROJECT_STATUS.md).

## Transições de cena

Use uma instalação com `xfade`, `concat`, `zoompan` e `ass`. Confira os efeitos disponíveis com `ffmpeg -hide_banner -h filter=xfade`. O campo `effect` permanece responsável pelo movimento da imagem. A partir da segunda cena, a entrada aceita dois campos opcionais. Exemplo de uma cena do roteiro:

```json
{
  "narration": "A luz se apagou.",
  "mediaKeywords": ["night sky"],
  "effect": "ZOOM_IN",
  "transition": "FADE_BLACK",
  "transitionDuration": 0.6
}
```

| Entrada | Comportamento |
|---|---|
| Ausente ou `CUT` | Corte direto. Omitir a duração. Única opção na primeira cena. |
| `FADE` | Fusão suave, padrão de 0,5 s |
| `FADE_BLACK` | Passagem pelo preto, padrão de 0,6 s |
| `DISSOLVE` | Dissolução granular, padrão de 0,5 s |
| `AUTO` | Escolha determinística conforme a categoria musical e a posição da cena |

O modo automático alterna dissolução e preto em `MYSTERIOUS`, fusão e corte em `CINEMATIC`, corte e preto em `DRAMATIC`. Em `CALM` e `INSPIRATIONAL`, usa fusão. A sequência começa na entrada da segunda cena. Se o resultado for corte, a duração informada para `AUTO` é ignorada.

Informe `transitionDuration` em segundos entre 0,1 e 1,5. A API arredonda para quadros a 30 fps, limita a sobreposição à menor cena adjacente menos um quadro e recorre ao corte se restarem menos de dois quadros. A duração total segue a narração. O reprocessamento lê o JSON salvo.

## Uso normal

1. Configure `PIXABAY_API_KEY`, `ELEVENLABS_API_KEY` e `ELEVENLABS_VOICE_ID` no ambiente do processo. O modelo pode ser ajustado com `ELEVENLABS_MODEL_ID`. A inicialização normal exige as três primeiras variáveis mesmo para reprocessar. Mantenha valores reais fora do repositório e do frontend.
2. Para música, coloque faixas autorizadas e os respectivos JSONs de créditos em `assets/audio/music/<mood>/`. Use a categoria em minúsculas. Sem faixa válida, a narração continua disponível.
3. Execute `mvn.cmd spring-boot:run`. A API usa `http://127.0.0.1:8080`. Execute o Vite na pasta irmã seguindo o README do frontend.
4. Use a interface para revisar o roteiro antes de confirmar. Cada geração nova pode consumir créditos. Se a resposta se perder, confira o processamento antes de reenviar. Os arquivos ficam em `storage/videos/`.

O servidor processa um vídeo por vez e aceita dois em espera. Em caso de 429, aguarde. Depois de reiniciar, consulte o ID pelo histórico. Um 404 permite tentar reprocessar a pasta local. Um 409 pode indicar processamento ativo ou insumos ausentes. O reprocessamento usa os arquivos salvos e substitui o MP4 ao concluir. Faça uma cópia se precisar preservar a versão anterior.
