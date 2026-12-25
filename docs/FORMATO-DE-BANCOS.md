# Bancos de questões: formato de importação

O PocketQuiz importa arquivos JSON UTF-8 **sem conexão com a Internet** via seletor de documentos Android. Bancos são armazenados na base privada SQLite do aplicativo.

## Bancos versão 2 (ResStudy)

Importe diretamente o objeto com `versao` igual a 2 e a lista `questoes`. Cada questão objetiva contém `enunciado` e de 2 a 10 objetos em `alternativas`, com `letra`, `texto` e `correta` booleana. As letras precisam ser consecutivas a partir de A, em qualquer ordem. Uma única alternativa deve estar correta, exceto quando `anulada` for verdadeira. Questões anuladas mantêm seus comentários e ficam fora da pontuação.

O app reúne `grande_area`, `tema_principal`, `temas_secundarios` e `etiquetas` nos filtros. Quando houver `contexto_ref`, o item correspondente em `contextos` fornece texto e imagens antes do enunciado. Use `imagens` no enunciado e `imagens_comentario` no comentário, seguindo as regras de Base64 e marcadores abaixo.

A importação converte os dados para o formato interno. O nome vem do arquivo. A exportação padrão preserva os dados de estudo sem reconstruir a taxonomia, os metadados editoriais ou a estrutura original da prova. Guarde o JSON de origem para edição.

## Formato legado HRPP (compatível)

```json
[
  {
    "numero": 1,
    "temas": ["Neurologia", "Emergências"],
    "tipo": "objetiva",
    "pergunta": "Exemplo de enunciado (fictício).",
    "opcoes": ["Alternativa A", "Alternativa B", "Alternativa C", "Alternativa D", "Alternativa E"],
    "gabarito": "Opção C",
    "comentario": "Comentário opcional do professor.",
    "imagens": [],
    "imagensComentario": []
  }
]
```

## Questões discursivas

Uma prova pode combinar questões objetivas e discursivas. Para uma discursiva, use um gabarito textual oficial e omita as alternativas. Exemplo fictício:

```json
[{"id":"prova-q003","numero":3,"tipo":"discursiva","pergunta":"Indique duas características descritas no texto.","gabarito":"Item 1: característica X (1 ponto). Item 2: característica Y (1 ponto).","comentario":""}]
```

Depois de escrever sua resposta, toque em **Mostrar gabarito**, compare os textos e indique **Correta**, **Parcialmente correta** ou **Incorreta**. O aplicativo registra a classificação. O rascunho fica disponível durante a sessão e na revisão imediata.

## Variações aceitas

A raiz pode ser um array ou objeto com `questoes`, `questions` ou `items`.

| Campo canônico | Alternativas |
| --- | --- |
| `pergunta` | `enunciado`, `question`, `text` |
| `opcoes` | `alternativas`, `options` |
| `temas` | `subjects`, `topics` |
| `tema` (texto único) | `assunto`, `subject` |
| `gabarito` | `resposta`, `answer`, `correctAnswer` |
| `comentario` | `comentários`, `comentarios`, `comment`, `comments`, `explicacao`, `explicação`, `explanation`, `comentário` |
| `imagens` | `images` |
| `numero` | `number` |

Gabarito das questões objetivas: `"Opção C"`, `"C"`, `"Alternativa C"`, `3` (base 1) ou texto completo da alternativa. Não se aceita `"0"` como índice. Entre 2 e 10 alternativas, com ao menos uma resposta inequívoca.

As imagens devem vir como Data URI com Base64 embutido, por exemplo `data:image/jpeg;base64,...` (JPEG, PNG ou WebP). **URLs remotas não são baixadas**: o aplicativo precisa ser utilizável em modo avião. Bancos externos que usam links precisam converter imagens para Data URI antes da importação.

## Um comentário opcional por questão

O aplicativo mantém **um único comentário opcional** por questão. `explicacao` e `comentario` são sinônimos: não existem duas seções diferentes na interface. Para bancos novos, use preferencialmente:

```json
"comentario": "Comentário didático sobre o raciocínio da questão."
```

Campos aceitos como entrada: `comentario`, `comentário`, `comentarios`, `comentários`, `comment`, `comments`, `explicacao`, `explicação` e `explanation`. Todos são normalizados para um único texto.

Para importar bancos antigos, objetos como `{"texto":"Análise","autor":"Professor A"}` são convertidos para um só comentário com atribuição no texto. Listas históricas de comentários também são consolidadas em **um único campo textual**; campos de explicação e comentário simultâneos e distintos são concatenados, evitando perda de informação na migração. Bancos novos **não devem usar listas**.

O campo é apresentado **após a confirmação da resposta**, ou **na revisão de simulados após sua entrega**. Questões sem comentário não mostram uma seção vazia. **Se a prova não tiver comentário de origem, utilize `"comentario": ""`; não produza explicações clínicas automaticamente nem adicione notas sobre o gabarito neste campo.** O valor vazio é válido no importador, no armazenamento e na exportação.

## Imagens nos comentários (a partir da versão 0.1.3)

O JSON aceita dois arrays independentes de figuras, sem conexão com a Internet:

- `imagens`: figuras, exames e tabelas do **enunciado**, visíveis durante a resolução.
- `imagensComentario`: figuras e tabelas dos **comentários**, exibidas somente depois de revelado o gabarito.

O texto do campo único `comentario` deve conter `[Imagem 1 do comentário]`, `[Imagem 2 do comentário]` etc. (em linhas próprias) para indicar a posição das imagens na sequência. O número corresponde ao índice de `imagensComentario` começando em 1. A importação verifica os marcadores, a ordem e os Data URI Base64, rejeitando dados inválidos. Os comentários permanecem texto com as imagens intercaladas e permitem ampliar as figuras. As imagens são preservadas também no SQLite, na exportação do banco e no backup completo. Bancos anteriores que não possuam `imagensComentario` continuam válidos.

As questões excluídas do cálculo oficial por critérios estatísticos/TRI **não** possuem classificação especial no PocketQuiz: se tiverem um gabarito utilizável, são tratadas como questões válidas. O app não suporta campo nem tag `desconsiderada`. A tag `Anulada` fica reservada a questões com erro factual objetivo confirmado; não é gerada automaticamente por critérios estatísticos.

## Identidade estável e questões anuladas

Para bancos novos, recomenda-se um campo `id` único por questão, estável entre versões:

```json
{
  "id": "prova-2026-q001",
  "numero": 1,
  "pergunta": "Enunciado de exemplo.",
  "opcoes": ["Alternativa A", "Alternativa B"],
  "gabarito": "Opção B",
  "comentario": "Comentário opcional.",
  "anulada": false,
  "temas": ["Exemplo"]
}
```

Se `id` estiver ausente, o app calcula uma identidade determinística a partir do enunciado e das alternativas, independentemente da ordem das questões e de futuras correções do gabarito. Uma alteração do enunciado ou das alternativas pode mudar a identidade; para correções editoriais com preservação de progresso, mantenha explicitamente o mesmo `id` somente quando se tratar da **mesma questão**.

**Questões anuladas:** use `"anulada": true` e `"gabarito": "ANULADA"`, sem inventar uma alternativa correta. **Nunca retire essas questões do banco.** O app as apresenta com a identificação **Anulada** na exploração e na consulta da questão; elas ficam fora das sessões pontuadas e das estatísticas de desempenho. O campo `comentario` permanece opcional e único.

## Backup e histórico de tentativas

O formato de backup `pocketquiz_backup_v1` continua aceito, inclusive para backups antigos. Exportações atuais incluem versão **2** do conteúdo, com campos opcionais `attempts` e `reviewSchedules` além de respostas/favoritos/simulados. Restaurar um banco de **mesmo nome e mesmo conjunto de questões** poderá mesclar respostas, tentativas e agendas sem excluir os dados locais; não há mesclagem indiscriminada de bancos diferentes. Use exportações JSON com progresso para transferir o histórico.

## Validação e limites da versão inicial

- JSON UTF-8 válido, até **50 milhões de caracteres**. A leitura de arquivos locais interrompe o processamento antes de ultrapassar esse limite, embora o banco ainda seja processado em memória.
- Até 50.000 questões por arquivo, 2–10 alternativas **não vazias** por questão; alternativas vazias são rejeitadas para não deslocar o índice do gabarito.
- Imagens codificadas até 8 milhões de caracteres Base64 por imagem.
- Um comentário opcional por questão. Objetos de comentários sem texto são rejeitados; listas legadas de até 100 elementos são consolidadas em um único texto.
- Importação atômica: caso uma questão falhe, nenhum item desse arquivo é inserido.
- Cada importação cria uma nova entrada de banco. A detecção automática de duplicatas e mesclagem é trabalho futuro.
- Questões com vários temas são filtráveis por qualquer um desses temas.
- Objetivas usam alternativas. Discursivas usam um espelho textual e autoavaliação.

## Segurança, direitos e qualidade

Importe apenas bancos cuja utilização seja permitida. **A presença de um arquivo JSON não comprova autorização para redistribuir questões ou imagens**. Confirme o gabarito e os enunciados na fonte original. Imagens Base64 e conteúdo de terceiros permanecem no aparelho; não são publicados automaticamente no repositório.

## Bancos importados pelo usuário e backups

**Exceção preservada:** o APK inclui o banco de demonstração `public/assets/aistudio/HRPP-2024_e074d6e6.json`, carregado uma única vez na primeira abertura se não houver outros bancos. Caso o usuário o exclua, ele não será recriado automaticamente. **Todos os demais bancos são adicionados pelo usuário**, sem busca ou download automático: obtenha um JSON por conta própria e selecione **Configurações → Importação → Importar banco JSON do dispositivo**, ou utilize **Colar JSON**. A importação local não depende de rede.

A seção **Configurações → Backup e exportação** cria um objeto JSON identificado por `"format": "pocketquiz_backup_v1"`, com bancos, questões, respostas, favoritos, tentativas, revisões e sessões. A exportação somente de questões produz um array JSON importável.

O código do app não solicita permissão `INTERNET` e não baixa imagens nem arquivos de questões. O usuário precisa verificar os direitos de uso de conteúdo obtido na Internet.

## Criar um banco a partir de prova e gabarito

Use o [prompt público de extração, conferência e validação](PROMPT-CRIAR-BANCOS-DE-QUESTOES.md) com uma IA e forneça as versões corretas do caderno e do gabarito definitivo. O prompt exige preservar todas as questões, inclusive anuladas, e deixar comentários sem fonte em branco.

## Auditar bancos já existentes

Para conferir questões, alternativas, figuras, tabelas, anuladas, espelhos discursivos e gabaritos diretamente com as fontes oficiais, use o [prompt de auditoria de bancos](PROMPT-AUDITAR-BANCOS-DE-QUESTOES.md). A auditoria não deve alterar o banco sem solicitação.
