# PocketQuiz — estudo por questões, 100% offline

*Outros idiomas: [English](README-en.md) · [Español](README-es.md)*

O **PocketQuiz** é um aplicativo **Android nativo** para estudar por questões de diferentes áreas, disciplinas, provas e avaliações. Desenvolvido em **Kotlin, Jetpack Compose e SQLite**, com prioridade para **funcionar sem conexão com a Internet**.

> **Princípio do projeto:** o aplicativo **não precisa de conta, servidor, login, sincronização ou Internet** para estudar. O APK inclui **um banco de exemplo HRPP 2024** para demonstração na primeira abertura; **os demais bancos são fornecidos e importados pelo usuário**, a partir de arquivos locais. O aplicativo **não baixa bancos automaticamente**.

## Identidade técnica do PocketQuiz

Como o aplicativo ainda não foi lançado, sua identificação interna também foi padronizada para **PocketQuiz**: `applicationId` e namespace `br.com.pocketquiz`, banco local `pocketquiz.db` e formato de backup `pocketquiz_backup_v1`. Não existe necessidade de migrar instalações publicadas. Os arquivos exportados utilizam o prefixo `pocketquiz-backup-`.

O nome dos bancos importados é derivado do arquivo **sem a extensão**; hífens (`-`) são apresentados com espaços em ambos os lados (` - `). A edição e exclusão dos bancos ficam em **Configurações → Gerenciar bancos de questões**, com confirmação antes de excluir.

A interface pode ser apresentada em **português, inglês ou espanhol**, selecionados em **Configurações → Idioma**. A escolha permanece após reiniciar; os enunciados e comentários dos bancos não são traduzidos.

**Atualizações de APKs de teste:** para instalar uma versão sobre outra sem desinstalar, ambas precisam usar o mesmo certificado de assinatura. Consulte [ASSINATURA-E-DADOS.md](docs/ASSINATURA-E-DADOS.md).

## Importação de bancos versão 2

A partir da versão 0.2.0, o PocketQuiz também lê bancos ResStudy com alternativas estruturadas, questões anuladas e filtros por área, tema e etiquetas. Veja o [formato dos bancos](docs/FORMATO-DE-BANCOS.md).

## Funcionalidades

| Área | Disponível no código |
| --- | --- |
| Bancos | Importar arquivos JSON do dispositivo, colar JSON, listar e excluir bancos |
| Questões | Enunciados, 2–10 alternativas, gabarito, **um comentário opcional por questão** e imagens Base64 |
| Organização | Filtrar por assunto/tema, questões não respondidas, erradas e favoritas |
| Estudo | Resolver e confirmar respostas, navegar entre questões, embaralhar e revisar |
| Simulados | Sessões cronometradas e resumo de acertos, erros e não respondidas |
| Estatísticas | Resultados por assunto, por banco e histórico dos simulados |
| Favoritos | Marcar e abrir questões para revisão |
| Dados locais | Persistência das questões, respostas, favoritos e simulados em SQLite |
| Backup | Exportar banco individual, exportar backup completo e restaurar dados de arquivo JSON |

**Não implementados:** sincronização online, download interno de bancos, importação direta de CSV/ZIP/PDF, conversão de URLs remotas de imagens, identificação automática de bancos duplicados e conferência científica dos gabaritos.

## Banco de exemplo incluído

Na **primeira abertura**, se ainda não existirem bancos cadastrados, o aplicativo carrega automaticamente o banco **HRPP 2024 (Exemplo)** do arquivo `public/assets/aistudio/HRPP-2024_e074d6e6.json`, incorporado ao APK. O banco original e a funcionalidade de demonstração foram **preservados**.

A carga é controlada por uma preferência local e ocorre **uma única vez após uma importação bem-sucedida**. Se o usuário excluir esse banco, ele não reaparece automaticamente ao abrir o app. É possível estudar o exemplo imediatamente, inclusive em modo avião. O banco fictício independente em [samples/exemplo-ficticio.json](samples/exemplo-ficticio.json) também continua disponível no repositório.

> O exemplo é a **única exceção** à regra de importação pelo usuário. Bancos adicionais não são buscados, baixados ou instalados sem uma ação explícita. Para redistribuir questões reais, confirme os respectivos direitos autorais.

## Histórico, revisão espaçada e segurança dos dados

O aplicativo passou a registrar **cada tentativa de resposta** (data, alternativa, acerto, modo e tempo), sem substituir as tentativas anteriores. A aba **Estatísticas** apresenta evolução por dia e tempo médio por assunto. O filtro **Revisões de hoje** reúne questões cujo prazo de revisão chegou, com intervalos progressivos de 1, 3, 7, 14, 30, 60 e 120 dias após acertos; erros reiniciam o intervalo.

As questões recebem um **identificador estável** derivado do enunciado e das alternativas, ou preservado de um campo `id` válido. Assim, reordenar questões não altera sua identidade. Questões com `"anulada": true` ou gabarito `"ANULADA"` são aceitas e preservadas no banco, mas **excluídas das sessões pontuadas**.

O backup JSON completo passou a incluir tentativas e agendamentos de revisão. Ao restaurar, bancos com **mesmo título e conjunto de questões idêntico** podem ter o progresso mesclado, mesmo que a ordem seja diferente; bancos diferentes são importados separadamente. Os backups antigos continuam aceitos. A mesclagem **não é sincronização online**. Se um banco for renomeado ou tiver conteúdo alterado, a restauração poderá criar outro banco.

**Proteção de dados:** pressionar Voltar não exclui bancos; a exclusão exige confirmação. O carregamento da biblioteca é sinalizado. **Não desinstale o app nem limpe seus dados para atualizar** antes de exportar um backup; APKs assinados com chaves diferentes não substituem uma instalação sem risco de perda de dados. Os testes de APK só terão assinatura estável entre execuções quando os segredos de assinatura forem configurados.

Veja [Proteção de dados e atualização de APKs](docs/ASSINATURA-E-DADOS.md) e o [ROADMAP de melhorias médias](ROADMAP.md). Histórico detalhado e revisões futuras começam a ser registrados com esta versão; tentativas passadas não são reconstruídas artificialmente.

## Como importar bancos de questões

1. **Obtenha um banco JSON** de fonte que autorize seu uso, por exemplo baixando-o previamente no navegador. A obtenção do arquivo pode exigir Internet; **a utilização do aplicativo não exige**.
2. Salve o arquivo `.json` no telefone (por exemplo na pasta Downloads) ou transfira-o de outro dispositivo.
3. Abra **Configurações → Importação** e toque em **Importar banco JSON do dispositivo**.
4. Selecione o arquivo no seletor de documentos do Android. Também é possível usar **Colar JSON** para pequenos bancos.
5. O banco será validado e armazenado no aparelho com **o nome do arquivo JSON importado como título** (incluindo `.json`). Abra-o na lista **Meus bancos** para estudar mesmo em modo avião.

O aplicativo aceita **vários bancos independentes**, sem necessidade de substituir os existentes. Cada nova importação cria uma nova entrada, inclusive se o arquivo já foi importado antes. Para excluir um banco, use a opção de exclusão dentro dele; a operação também remove o progresso associado.

### Formatos aceitos

O formato principal é **JSON UTF-8**, como o exemplo fictício em [samples/exemplo-ficticio.json](samples/exemplo-ficticio.json):

```json
[
  {
    "numero": 1,
    "temas": ["Neurologia", "Exemplo"],
    "tipo": "objetiva",
    "pergunta": "Enunciado fictício de uma questão.",
    "opcoes": ["Alternativa A", "Alternativa B", "Alternativa C"],
    "gabarito": "Opção B",
    "comentario": "Comentário opcional da questão."
  }
]
```

Também são reconhecidos alguns nomes equivalentes de campos em inglês e português; o objeto raiz pode usar `questoes`, `questions` ou `items`. O gabarito pode ser uma letra, texto equivalente, número de 1 a N ou a alternativa completa. **Não** utilize índices iniciados em zero como gabarito numérico de entrada.

- Suporte previsto para arquivos de até **50 milhões de caracteres** e **50.000 questões**. O processamento atual ainda mantém o texto e questões na memória; bancos próximos desses limites precisam de testes em aparelhos com pouca RAM.
- Cada questão deve ter de **2 a 10 alternativas não vazias** e um único gabarito válido.
- Imagens devem estar embutidas como `data:image/jpeg;base64,...`, `data:image/png;base64,...` ou `data:image/webp;base64,...`. **Links externos não são baixados**.
- O formato atual é de **questões objetivas de resposta única**; formatos de resposta múltipla ou discursivos precisam de implementação específica.

### Um comentário opcional por questão

Cada questão pode ter **nenhum ou um comentário**. Não existem campos separados para "explicação" e "comentário": são sinônimos. O campo recomendado para novos bancos é `comentario`, com valor em texto simples; o importador reconhece também `explicacao`, `explanation`, `comment`, `comentarios` e `comments`.

No modo **Estudo**, o app apresenta o único campo **Comentário**, se preenchido, depois da confirmação da resposta. No **Simulado cronometrado**, o texto permanece oculto durante a prova e pode ser visto na revisão após a entrega. Questões sem comentário não mostram campo vazio.

Para compatibilidade com bancos legados, também são lidos objetos contendo texto e autor (convertidos para um único texto), além de listas históricas, reunidas num único comentário. Quando um arquivo antigo contém simultaneamente "explicação" e "comentário" com textos diferentes, o aplicativo os reúne em um só campo para evitar perda de conteúdo. O comentário é preservado na base local SQLite, na exportação de questões e em backups JSON.

Leia a referência completa em [docs/FORMATO-DE-BANCOS.md](docs/FORMATO-DE-BANCOS.md).

**Auditar bancos importáveis:** use o [prompt de auditoria de fidelidade e gabaritos](docs/PROMPT-AUDITAR-BANCOS-DE-QUESTOES.md) para confrontar o JSON com a prova e o gabarito definitivo, incluindo questões discursivas e anuladas.

**Criar seu próprio banco com uma IA:** consulte o [prompt público para transcrever uma prova e conferir o gabarito definitivo](docs/PROMPT-CRIAR-BANCOS-DE-QUESTOES.md). As questões anuladas são preservadas e marcadas no aplicativo; comentários não fornecidos permanecem vazios.

## Estudo, simulados e acompanhamento

Abra um banco, escolha o tema e o filtro de questões, defina a ordem e inicie o estudo ou o **simulado cronometrado**. Ao tocar em **Começar estudo**, o app continua automaticamente na primeira questão ainda não respondida após a última resposta registrada (saltando questões já respondidas e retornando ao início se houver lacunas anteriores). **Quando todas as questões disponíveis na seleção tiverem sido respondidas, o estudo recomeça pela primeira questão.** A função respeita filtros; com embaralhamento ativado, prioriza uma questão não respondida da nova ordem aleatória. Simulados cronometrados sempre começam do início. No estudo, o gabarito e o comentário opcional aparecem após confirmar a alternativa; no simulado, ambos são acessados na revisão posterior à entrega. A área de estatísticas acompanha o desempenho registrado e permite acessar questões por especialidade.

A opção de revisão permite estudar respostas já registradas. Os resultados e as marcações de favoritas ficam na base SQLite **privada do aplicativo**.

## Backup e transferência para outro aparelho

Na aba **Configurações**, seção **Backup e exportação**, você pode:

- Exportar todos os bancos e o progresso em um **backup JSON completo**.
- Exportar um único banco **somente com questões**, para compartilhar um formato que pode ser importado por outra instalação.
- Exportar um único banco **com respostas, favoritos e simulados**, ou restaurar um backup completo.
- Copiar um backup JSON para a área de transferência ou colar seu conteúdo (evite essa opção para backups grandes ou dados sensíveis).

Os backups são salvos no **local escolhido pelo usuário** pelo seletor Android. A restauração acrescenta bancos ao catálogo; **não substitui nem deduplica automaticamente** os bancos existentes. Recomenda-se salvar uma cópia de segurança antes de atualizar, limpar dados ou desinstalar o aplicativo.

Por padrão, o aplicativo desabilita o **backup automático do Android** para evitar cópias não intencionais por serviços do sistema. O backup manual via JSON é o mecanismo previsto.

## Como compilar e testar

**Requisitos:** Android Studio com suporte ao **Android Gradle Plugin 8.13.0**, **Kotlin 2.1.0**, **JDK 17** e **Android SDK 35**. O app suporta **Android 8.0 (API 26) ou superior**.

1. Clone ou baixe este repositório e abra a pasta raiz no Android Studio.
2. Execute **Sync Project with Gradle Files**; o SDK e dependências podem precisar de Internet **somente para a compilação**.
3. Execute `app` num dispositivo/emulador ou gere o APK de debug.
4. Em sistemas com Gradle instalado, use `gradle :app:testDebugUnitTest :app:assembleDebug`. Em Linux/macOS, também é possível usar `./gradlew :app:testDebugUnitTest :app:assembleDebug`.
5. O APK de debug, após **build bem-sucedido**, estará em `app/build/outputs/apk/debug/app-debug.apk`. O [GitHub Actions](https://github.com/pablopcsantos/pocket-quiz-app/actions/workflows/android.yml) também executa testes e tenta disponibilizar o APK como artefato.

**Não é preciso distribuir um arquivo `debug.keystore`**: a assinatura de debug padrão do Android é gerenciada pelo ambiente de desenvolvimento.

### Verificações recomendadas

- Verifique o banco de exemplo HRPP 2024 na primeira abertura; feche e reabra o app e confirme que ele não foi duplicado. A exclusão pelo próprio usuário não deve causar nova importação automática.
- Importe [samples/exemplo-ficticio.json](samples/exemplo-ficticio.json), resolva questões e feche/reabra o app: o progresso deve continuar disponível.
- Importe um JSON com `comentario`, corrija a questão e verifique o único campo **Comentário**. Importe outro sem comentário e confirme que o campo não aparece.
- Inicie um simulado cronometrado e confirme que o comentário só aparece na revisão após a entrega.
- Ative **modo avião** e teste importação de arquivo local, questões, imagens Base64, filtros, revisão, favoritos, simulado e estatísticas.
- Exporte as questões e o backup completo; restaure em uma instalação de teste e confira gabaritos, comentário e progresso.
- Tente importar JSON malformado, gabarito incorreto e alternativa vazia: o erro deve ser exibido sem criar banco parcial.
- Teste bancos grandes e imagens em aparelhos reais; ainda não há validação completa de desempenho/memória.

## Arquitetura e privacidade

- **UI:** Jetpack Compose / Material 3, ViewModel e StateFlow.
- **Armazenamento:** SQLite (`QuizStore`), sem serviços remotos.
- **Importação:** seletor de documentos Android (Storage Access Framework), processamento e validação local.
- **Backups:** JSON exportado/restaurado localmente; o usuário controla o destino.
- **Conectividade:** o `AndroidManifest.xml` **não solicita permissão `INTERNET`**. Nenhuma API de rede ou conta é necessária para funcionamento.
- **Conteúdo:** o banco de exemplo HRPP 2024 está empacotado no APK e é carregado apenas na primeira abertura, quando a biblioteca está vazia. Os **demais bancos são importados pelo usuário** a partir de arquivos locais. O arquivo do exemplo está em `public/assets/aistudio/`; sua redistribuição requer a verificação das permissões e direitos aplicáveis.
- **Origem:** arquitetura própria baseada em ideias gerais de apps de quiz; nenhum código do Nazo (GPL-3.0) foi incorporado nesta implementação.

O aplicativo **não verifica automaticamente** se questões, comentários e gabaritos de terceiros estão corretos. A responsabilidade pela origem e qualidade dos bancos é de quem os disponibiliza e utiliza.

## Estado do projeto

**Versão de desenvolvimento (0.1.0).** Código sujeito a correções após os testes do GitHub Actions e de instalação em aparelho real. Funcionalidades futuras incluem outros formatos de importação (CSV e ZIP com imagens), importação incremental/streaming, detecção de duplicatas e aprimoramento dos simulados.

## 👤 Autoria e desenvolvimento

O **PocketQuiz** é um aplicativo móvel Android desenvolvido de forma independente por **Pablo Phillipe Cândido dos Santos**, destinado ao estudo e à revisão de questões de diferentes áreas do conhecimento. Permite importar bancos JSON do dispositivo, resolver questões offline, realizar simulados e acompanhar o desempenho localmente.

O desenvolvimento contou com ferramentas de inteligência artificial generativa como recurso auxiliar, permanecendo sob responsabilidade do autor a **concepção, implementação, integração e verificação** do projeto. A utilização de IA não implica autoria do software por essas ferramentas.

Currículo Lattes: [http://lattes.cnpq.br/9500873674712528](http://lattes.cnpq.br/9500873674712528)

### Imagens nos comentários (versão 0.1.3)

Além do campo `imagens` (figuras do enunciado), o PocketQuiz aceita `imagensComentario` (Data URI Base64 PNG/JPEG/WebP). Cada figura do comentário deve ser indicada no texto com `[Imagem 1 do comentário]`, `[Imagem 2 do comentário]` etc., na ordem em que deve aparecer. Essas imagens ficam ocultas até a revelação do gabarito, podem ser ampliadas e são preservadas no armazenamento, na exportação e nos backups. Bancos antigos sem esse campo continuam compatíveis. Não existe classificação de questão “desconsiderada” ou pontuação pela TRI no app: questões com gabarito permanecem válidas, e somente `anulada: true` com `gabarito: "ANULADA"` ativa a tag **Anulada** e desabilita a pontuação.
