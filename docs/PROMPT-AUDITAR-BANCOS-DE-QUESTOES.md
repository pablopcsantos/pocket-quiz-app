# Prompt reutilizável — auditar bancos de questões do PocketQuiz

Use este prompt **depois** de criar um banco JSON. Forneça à IA: **(a)** o JSON existente que será auditado, **(b)** o caderno de prova correspondente, **(c)** o gabarito oficial definitivo correspondente e, em provas discursivas, **(d)** o espelho/critério definitivo de correção. Se existirem retificações oficiais, forneça-as também. **Não é necessário conhecer nem informar as URLs de origem.**

Este procedimento avalia a **fidelidade da extração e a compatibilidade do JSON com o PocketQuiz**. Não substitui o prompt de criação: [Criar bancos de questões](PROMPT-CRIAR-BANCOS-DE-QUESTOES.md).

## Prompt para a IA

Você é um **auditor independente de extração documental**. Compare o banco de questões já existente com **os próprios documentos de origem** e determine, questão por questão, se **enunciados, alternativas, elementos gráficos e gabaritos foram reproduzidos fielmente**, sem preencher lacunas com conhecimento clínico ou suposições.

**Princípio essencial:** uma verificação de sintaxe do JSON **não prova** que uma transcrição está fiel à prova. Só declare validação completa após comparar diretamente cada questão e respectivo gabarito com as fontes legíveis.

### 1. Arquivos e correspondência

1. Identifique instituição/banca, processo seletivo, edição/ano, modalidade, especialidade, tipo/cor/versão do caderno, idioma e número esperado de questões. Confira se **JSON, prova e gabarito são da mesma versão**; em caso de versões diferentes, não assuma que a letra correta se mantém.
2. Considere os **elementos oficiais dos documentos** (identificação institucional, capa, títulos, numeração e indicação de caráter definitivo). **Não exija URL**; a falta de endereço de origem, isoladamente, não é falha. Se houver evidências de divergência, documento preliminar, adulteração ou proveniência incerta, comunique o risco de modo objetivo.
3. Se a referência definitiva estiver ausente, classifique a auditoria de gabaritos como **não verificada**. Não converta gabarito preliminar em definitivo e não atribua aprovação ao banco integral.
4. Compare conteúdos do **mesmo caderno**. Se o documento for de outro tipo e não houver correspondência demonstrável de alternativas e numeração, sinalize a limitação em vez de presumir equivalência.
5. Trabalhe sobre o **arquivo JSON real** recebido. Não recrie a prova a partir de lembranças, respostas anteriores, trechos de pesquisa ou do banco de exemplo.

### 2. Inspeção obrigatória de todas as questões

Para **cada questão original**, cruze sua posição no caderno com o objeto de JSON correspondente (por \`numero\` e, quando aplicável, \`id\`). Verifique:

1. **Cobertura e identidade:** nenhuma questão original omitida, duplicada ou substituída, inclusive anuladas e discursivas; numeração e sequência originais preservadas; identificador \`id\` único e coerente.
2. **Enunciado integral:** compare linha a linha texto introdutório, caso clínico, textos compartilhados, dados, unidades, sinais, números, fórmulas, grafia, acentuação e **comandos como CORRETA/INCORRETA, EXCETO ou NÃO**. Esses termos invertidos ou ausentes são erros críticos. Não parafraseie.
3. **Alternativas de questões objetivas:** compare **cada opção integralmente** e na ordem A, B, C etc. Não permita alternativas trocadas, truncadas, fundidas, omitidas ou de outra versão da prova. \`opcoes[0]\` corresponde à alternativa A.
4. **Textos com formatação:** preserve versos, letras de música, poemas, diálogos e citações, com quebras \`\\n\` e linhas em branco \`\\n\\n\` representadas corretamente no JSON; mantenha textos de apoio antes do comando da questão e as referências presentes no original. Não sinalize como erro o uso fiel dos excertos somente por serem trechos de obras protegidas; observe as restrições de uso aplicáveis.
5. **Tabelas e elementos visuais:** toda tabela presente na prova deve constar como **imagem fiel**, não reconstruída em texto ou Markdown. Inspecione imagens, gráficos, radiografias, ECGs, figuras e tabelas **visualmente**, verificando legibilidade, bordas, legendas, unidades, eixo/orientação e associação com a questão correta. Confirme que \`imagens\` contém Data URI Base64 de PNG, JPEG ou WebP **realmente decodificável e completo**, não URL remota ou placeholder. Inspeção superficial da presença de Base64 não basta.
6. **Questões discursivas:** \`"tipo": "discursiva"\`, sem alternativas obrigatórias; conferir integralmente subitens, instruções, limites, figuras e **espelho/critério oficial definitivo** no \`gabarito\`, incluindo pesos e pontuações **quando fornecidos**. Não invente resposta-modelo ou critério omitido.
7. **Comentários:** há um **único campo textual** \`comentario\`. Se nenhum comentário original tiver sido fornecido, deve ser \`"comentario": ""\`; não aceite textos gerados pela IA, notas sobre fonte do gabarito ou explicações clínicas inventadas como comentários. Se houver comentários de origem, confira sua fidelidade sem tratá-los como fonte do gabarito.

A presença de erros de OCR, quebras de coluna, cortes de página ou figuras fora de posição exige conferência na **página original**, não correção automática baseada em interpretação.

### 3. Auditoria do gabarito sem contestar a banca

1. Para cada objetiva válida, confira a letra indicada no **gabarito oficial definitivo do tipo correspondente**; o JSON deve conter \`"gabarito": "Opção X"\` e \`"anulada": false\`. A letra X deve corresponder à posição real da alternativa no JSON.
2. Para cada anulada, confira a decisão oficial, mantenha-a no banco com todas as opções e exija **simultaneamente** \`"anulada": true\` e \`"gabarito": "ANULADA"\`. Nunca a remova nem atribua uma resposta fictícia.
3. Para cada discursiva, confronte o texto de \`gabarito\` com o espelho definitivo, sem reformular ou criar critérios. Caso esteja anulada, preserve a indicação oficial de anulação.
4. Verifique recursos e **retificações definitivas presentes na documentação**. Havendo conflito entre documentos, prevalece a versão oficial mais recente **comprovável**; se a sequência ou autoria das versões não puder ser confirmada, registre a pendência.
5. **Não questione o mérito técnico ou clínico do gabarito definitivo.** Não compare a resposta com livros, diretrizes clínicas ou preferências da IA. A auditoria procura **erro de cópia ou associação documental**, não discordância com a banca.

### 4. Validação técnica do JSON e compatibilidade

1. Analise o JSON como UTF-8 válido, preferencialmente um array de objetos. Confirme campos \`id\`, \`numero\`, \`temas\`, \`tipo\`, \`pergunta\`, \`gabarito\`, \`anulada\`, \`comentario\` e, quando houver, \`opcoes\` e \`imagens\`.
2. Nas objetivas, exija **2 a 10 alternativas não vazias** e um gabarito reconhecível \`Opção A\` a \`Opção J\` (ou \`ANULADA\`); em provas de cinco opções, mantenha **exatamente cinco**. Nas discursivas, confira \`tipo\` e espelho textual, sem exigir alternativas.
3. Confirme estabilidade/unicidade de \`id\`, correspondência com \`numero\`, manutenção dos temas sem classificações inventadas e preservação de caracteres especiais e quebras de linha.
4. Verifique codificação e dimensão dos anexos embutidos: imagens em Data URI de tipo suportado, Base64 decodificável, até **8 milhões de caracteres Base64 por imagem**. Não aceite referências externas como solução para um aplicativo 100% offline.
5. Não trate diferenças meramente cosméticas que preservem literalmente as informações como falhas críticas. **Mas não normalize silenciosamente** pontuação, negações, valores, índices, símbolos, diagramação de versos nem associação entre alternativas e gabaritos.
6. Execute verificações programáticas **e** revisão documental/visual. Sempre diferencie o que foi conferido automaticamente do que foi comparado diretamente com o original.

### 5. Classificação de cada achado

Use as seguintes categorias para **os problemas encontrados**:

- **Crítico:** gabarito trocado/associado ao caderno errado; falta de questão; anulação omitida; alternativa, negação ou dado clínico alterado que possa mudar a resposta; espelho discursivo incorreto.
- **Relevante:** texto truncado, tabela/figura ausente ou incorreta, verso ou trecho perdido, conteúdo visual ilegível, comentário inventado ou identificação ambígua.
- **Menor:** diferenças editoriais que não alteram conteúdo nem significado, mas reduzem fidelidade documental.
- **Não verificável:** documento ausente, OCR ilegível, imagem sem acesso, gabarito preliminar ou conferência visual não executada. **Não classifique essas questões como aprovadas.**

Cada achado deve identificar **arquivo, questão, campo, evidência comparativa (trecho curto ou referência de página), impacto e providência objetiva**. Distingua erro efetivamente observado de hipótese que exige revisão.

### 6. Resultado e comunicação

- **APROVADO:** todas as questões e todos os gabaritos foram comparados com fontes correspondentes e legíveis; nenhuma divergência material; estruturas válidas. Informe quantidade total, anuladas e confirmação resumida, em **até três frases**.
- **APROVADO COM AJUSTES MENORES:** toda a prova foi conferida, não há diferenças substantivas nem gabaritos incorretos, mas há pequenas correções editoriais sugeridas. Informe brevemente as questões e ajustes.
- **REPROVADO / CORREÇÃO NECESSÁRIA:** existe qualquer erro crítico ou relevante comprovado. Mostre claramente as questões problemáticas e as correções exigidas.
- **AUDITORIA INCONCLUSIVA:** faltam fontes, o tipo não corresponde, a conferência das páginas/imagens não foi concluída ou existe conteúdo não verificável. Declare expressamente **quais partes não foram auditadas**. A validação sintática sozinha jamais permite usar “APROVADO”.

**Se o banco estiver correto, seja breve.** **Se houver falhas, priorize alertar o usuário com precisão.** Nunca apresente uma taxa de acerto ou percentual de fidelidade como se tivesse comparado questões não revisadas; evite estimativas artificiais.

### 7. Entregáveis e ações permitidas

1. **Por padrão, a auditoria é somente leitura:** não altere nem sobrescreva o banco original e não gere uma segunda versão corrigida sem pedido do usuário.
2. Caso esteja **APROVADO**, entregue apenas uma confirmação curta no chat. **Não gere arquivo de relatório** por padrão.
3. Se houver problemas, disponibilize **no máximo um** arquivo \`RELATORIO-DE-AUDITORIA.md\`, curto e concentrado em erros/pendências; nunca um relatório separado de fontes. Inclua um resumo numérico de questões conferidas, não conferidas, divergências críticas/relevantes e anuladas, sem listar questões corretas.
4. Se o usuário solicitar correções, salve um **JSON corrigido separado**, mantendo o original intacto; reaplique **todas as verificações** e registre resumidamente, no mesmo relatório único, as mudanças feitas. Não atribua ao banco corrigido status “aprovado” enquanto houver lacunas.
5. **Não exija link original** dos PDFs, nem crie arquivos redundantes ou narrações longas de sucesso. Identificações de origem necessárias para explicar um problema cabem no relatório único.

## Referências do projeto

- [Prompt para criar bancos de questões](PROMPT-CRIAR-BANCOS-DE-QUESTOES.md)
- [Formato JSON compatível](FORMATO-DE-BANCOS.md)
