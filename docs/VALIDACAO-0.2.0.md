# Validação do Nexus 0.2.0

Rodada local na passagem de 29 para 30 de dezembro de 2026. A versão anterior e o relatório de 0.1.0 continuam na pasta do projeto. Números abaixo contam casos JUnit. As verificações manuais e de empacotamento são descritas separadamente.

## Entrega verificada

| Propriedade | Resultado |
|---|---|
| Pacote | app.nexus |
| Versão | 0.2.0, código 2 |
| Arquivo | `Nexus-0.2.0-teste.apk` |
| Tamanho | 10.277.687 bytes |
| SHA-256 | `96A66516AE6DE6557C49A8CF85C3811BABE4B92E08558125F9C0E520E7EAAF07` |
| Build | Debug, testes Android e release concluídos com Gradle offline. JDK 21, API de compilação e alvo 37 |
| Assinatura | APK Signature Scheme v2 verificado. Mesmo certificado de desenvolvimento local do APK 0.1.0. Release sem depuração. A chave não acompanha os arquivos |
| Alinhamento | Verificado com zipalign, alinhamento de bibliotecas de 16 KiB e geral de 4 bytes |
| Análise | Lint vital de release aprovado. Lint debug com 0 erros e 5 avisos. Três referências a POST_NOTIFICATIONS e o atributo localeConfig dependem de recursos de plataforma. O último sugere combinar ícone e título em uma única View no widget |
| Idiomas | 337 chaves em cada conjunto de inglês, português brasileiro e alemão, com paridade de nomes |
| Publicação | Nenhuma publicação remota |

O executável de entrega instalado por atualização nos dois Galaxy teve seu hash conferido diretamente sobre o APK instalado. O pacote auxiliar de instrumentação foi removido após o uso. Não houve mudança de rede, ajuste de firmware, autorização do Shizuku no S25 ou alteração do servidor compartilhado. Ao fim dos testes, o serviço de monitoramento e o leitor auxiliar estavam inativos em ambos. O emulador temporário e seus processos auxiliares foram encerrados. O servidor ADB preexistente foi preservado.

## O que já existia na 0.1.0

A revisão partiu do código local, dos guias de uso e validação, dos testes e do projeto compactado da versão anterior. A base já era Kotlin com Compose, uma Activity, um ViewModel e um coordenador de escopo de processo. A evolução ficou nos módulos do Nexus. Consulte o [guia de uso](../README.md), as [novidades](../CHANGELOG.md) e a [referência visual do Spectra](../NOTICE.md).

| Componente | Base aproveitada | Evolução da 0.2.0 |
|---|---|---|
| Tema e navegação | Quatro destinos, modos de tema, cores, formas Expressive, vibração, barra flutuante | Cores de métricas e estados separadas, animações, atalhos, mais opções de layout |
| Rede e sessão | NetworkSource, Probes, política de dados, pausa e serviço de primeiro plano | Sinal e geração de Wi-Fi, leitura passiva local, Jogos, alertas, eventos e consumidores do mesmo fluxo |
| Diagnóstico | Conectividade, DNS, TCP e HTTPS individuais ou em sequência, com cancelamento | Grade Bento, horários, estado de cada teste, detalhes e analisador por canal |
| Estatísticas e gráficos | Tempos e taxas por trecho, curvas, estatísticas e indicação de falhas | Zoom, janelas, eventos, consulta por amostra, séries combinadas e tratamento das lacunas |
| Histórico | SQLite, retenção, comparação por trecho, exclusão e exportação JSON e CSV | Resumo pesquisável, seleção contextual, diagnóstico na comparação, diferenças percentuais, relatório e recuperação |
| Acesso | Cliente Shizuku, leitor Binder e interpretadores independentes por comando | Resumo na tela de ajustes e eventos de perda e retorno no coordenador de sessão |
| Integrações | Notificação de monitoramento | Janela flutuante, widget, duas entradas do painel rápido e notificações de alerta |

A comparação por SHA-256 com o ZIP anterior confirmou conteúdo idêntico em `brand.xml`, nas duas definições do ícone de inicialização, nos três arquivos Kotlin de acesso avançado, nas três classes unitárias e nas três classes instrumentadas originais. A atualização não cria uma segunda rotina de sondagem para as integrações.

## Testes locais

| Classe | Aprovados |
|---|---:|
| MetricsTest | 45 |
| PrivacyTest | 19 |
| AdvancedTests | 14 |
| ProfileTest | 6 |
| AlertsTest | 8 |
| SeriesTest | 7 |
| SurveyTest | 5 |
| Total | 104 |

Todos os 78 testes unitários da versão anterior foram conservados. Os testes novos incluem codificação das preferências, recuperação de campos antigos, sanitização das notas em JSON e CSV, reordenação, limiares de sinal, janela de falhas, silêncio, intervalo entre alertas, recuperação de rede, lacunas, extremos em 12 mil pontos, porcentagens, geração Wi-Fi e sobreposição estimada. A série longa mede a lógica de seleção e de redução dos pontos. Não é uma medição de quadros por segundo.

## Testes instrumentados

| Ambiente e casos | Aprovações | Falhas | Ignorados |
|---|---:|---:|---:|
| Emulador Android 16, StorageTest | 8 | 0 | 0 |
| Emulador, SessionTest | 3 | 0 | 0 |
| Emulador, NexusTest | 10 | 0 | 0 |
| Emulador, EvolutionTest | 7 | 0 | 0 |
| Emulador, FieldTest | 3 | 0 | 0 |
| Emulador, InteractionTest | 2 | 0 | 0 |
| Emulador, repetição de navegação em alemão e largura de 320 dp | 1 | 0 | 0 |
| Emulador, repetição de navegação em inglês e paisagem | 1 | 0 | 0 |
| S24 Ultra, FieldTest | 3 | 0 | 0 |
| S24 Ultra, AccessTest com permissão real | 3 | 0 | 0 |
| S25 Ultra, FieldTest | 3 | 0 | 0 |
| Total nas rodadas finais | 44 | 0 | 0 |

**148 execuções nas rodadas finais, 148 aprovadas, 0 reprovadas e 0 ignoradas.** São 104 unitárias e 44 instrumentadas, com repetições por ambiente. Os três casos de AccessTest exigem Shizuku autorizado. Foram executados no S24 e ficaram fora da bateria do S25 e do emulador. Os de interface foram destinados apenas ao emulador. As demais verificações pendentes aparecem no roteiro de campo. A suíte principal de 33 casos no emulador levou 103,806 s. Somando a primeira bateria, o reteste dirigido e as duas baterias de 44 antes e depois do ajuste final do widget, foram 118 execuções instrumentadas durante o desenvolvimento da 0.2.0, com 116 aprovações e as duas falhas corrigidas descritas a seguir.

### Histórico de correções

A contagem de 148 considera somente a bateria final de cada ambiente. Na primeira bateria de 27 testes instrumentados, 25 passaram e 2 falharam. A ação privada do widget e do atalho podia chegar antes de o ciclo de vida registrar o estado RESUMED. No editor, o último deslocamento de uma sequência de arraste podia ser aplicado depois do cálculo do destino. A ação agora aguarda a retomada real e o editor calcula o destino ao soltar. O reteste focado de ambos, mais a renderização dos widgets, passou nos três casos. Na revisão do widget foi corrigida a duração abaixo de um segundo. O início pelo widget também volta ao Monitor quando a janela principal precisa ser exibida, mesmo que o usuário tenha deixado as Configurações abertas.

Na primeira rodada unitária ampliada, um teste de privacidade procurava o termo genérico que também aparecia no cabeçalho `private_dns`. A asserção passou a verificar separadamente os valores privados inseridos no teste. Durante o desenvolvimento houve erros intermediários de compilação incluindo uma colisão com a anotação Rule do JUnit, alterações de fontes durante uma compilação e uso de tema dentro de uma transição. O lint também detectou uma chamada obsoleta no atalho. O caminho atual usa PendingIntent. A compilação completa e a rodada de lint passaram depois das correções.

### Verificação da atualização e do estado

- No emulador temporário, foi instalado o APK anterior 0.1.0 do diretório local. Uma sessão TCP real produziu 8 sucessos em 40,302 s. O tema foi alterado para escuro. A instalação sobre a versão anterior conservou a preferência e o único registro, com os 8 sucessos, média de 221,34 ms e gráfico. O APK anterior permanece na pasta de entregas do projeto original.
- O teste de migração também criou uma base SQLite com a definição da versão 1, um ID conhecido e uma amostra compactada no formato original. A abertura na versão 2 preservou ID, destino, duração e valor de latência. Uma nova gravação manteve o registro anterior.
- Na sessão do emulador foi aberto o acesso especial pela opção de monitor flutuante, com autorização na tela do próprio Android. A janela foi movimentada, o menu aberto, um marcador criado e a janela ocultada. Em seguida o processo do Nexus foi interrompido para teste. Após reabrir com o APK corrigido, apareceu uma sessão interrompida de 1 min e 1 s com 12 sondagens recuperadas. A captura anterior ao encerramento já indicava 1 min e 3 s. Isso demonstra o limite do último salvamento.
- Os testes exercitaram início duplicado, pausa e retomada, retorno da Activity, limite de visibilidade, botão Encerrar da notificação, proteção de redes tarifadas e estados de rede introduzidos no coordenador de teste. A troca de rede controlada em memória não comprova mudança de rádio em aparelho físico.
- Foram exercitados tráfego visível sem sondagens, reorganização por gesto real no Compose, ocultação e restauração dos cartões, diagnóstico individual, sequência completa, cancelamento, Jogos, marcação e edição posterior, comparação, ampliação do gráfico, zoom por controle e seleção de valor por toque. A entrega de notificação silenciosa e o estado opcional desativado foram verificados no emulador.
- Os três layouts do widget foram criados com RemoteViews e aplicados em uma hierarquia de teste. A ação usada por widget e painel foi entregue pelo PendingIntent real, incluindo repetição de início e encerramento. Isso não comprova o comportamento de cada launcher ou painel de fabricante.
- No launcher do emulador, foi adicionado e redimensionado o widget. O layout ampliado exibiu o horário, as métricas em duas colunas, a curva e o botão de início. O retorno de Configurações ao Monitor foi conferido pelo botão do widget com o APK de entrega. O teste de RemoteViews verificou os 358 ms de uma sessão curta.
- O analisador Wi-Fi foi exercitado com permissão de localização precisa concedida uma vez no emulador. O Android forneceu uma entrada na banda de 2,4 GHz. A verificação de sobreposição com várias redes ficou nos testes de lógica. Nenhum nome ou identificador da rede foi incluído no relatório.
- Os atalhos foram adicionados somente ao painel rápido do Android 16 emulado. Por toque, foi iniciada uma sessão e ativada a janela flutuante com seu gráfico. Os dois atalhos mudaram para o estado ativo. Ao encerrar pelo atalho de monitoramento, a janela saiu da tela e foi possível abrir o relatório de 28,62 s com seis sucessos de TCP e média de 371,73 ms. P95 ficou indisponível. A tela cheia mostrou a série TCP e o jitter na mesma escala em milissegundos. Por toque, aos 21,199 s, foram lidos 426,75 ms e 141,839 ms respectivamente. A duração mede apenas este ensaio.

## Confirmação nos Galaxy

Em ambos, o Android respondeu com versão 17 e propriedade One UI 90000. Nenhuma capacidade foi liberada ou bloqueada com base nisso. A atualização sobre a versão 0.1.0 manteve o identificador de instalação de cada aparelho. A sequência de aberturas relatada no S25 ocorreu durante a bateria de visibilidade da versão anterior, descrita na [validação da 0.1.0](VALIDACAO.md). Não foi repetida nos Galaxy. Os testes físicos foram instrumentados sem interface. Nenhuma permissão de tela flutuante, localização ou notificação foi alterada neles.

| Verificação | Galaxy S24 Ultra | Galaxy S25 Ultra |
|---|---|---|
| Pacote anterior | 0.1.0, sem depuração | 0.1.0, depuração |
| Após atualização | 0.2.0, sem depuração | 0.2.0, sem depuração |
| Testes públicos | 3 de 3 | 3 de 3 |
| Preferências | Legíveis, ida e volta da codificação idêntica | Legíveis, ida e volta da codificação idêntica |
| Histórico lido na versão 2 do banco | 3 registros e 3 pontos | 8 registros e 9 pontos |
| Rádio | Wi-Fi 7, sinal disponível | Wi-Fi 7, sinal disponível |
| Rede | Validada, RX e TX disponíveis | Validada, RX e TX disponíveis |
| Conexão, DNS, TCP e HTTPS | Sucesso nos quatro | Sucesso nos quatro |
| Testes com Shizuku | 3 de 3 | Não executados, sem autorização confirmada |

Os números de registros são os lidos **depois** da atualização. Não houve cópia prévia dos bancos privados dos Galaxy. A verificação direta antes e depois foi realizada no emulador e na base de teste. A leitura de registros no aparelho não é prova de equivalência byte a byte com a instalação antiga.

### Shizuku no S24 Ultra

O servidor e o leitor responderam com UID 2000, ADB Shell. Cancelar o leitor limpou sua identidade e os resultados pendentes. Uma nova vinculação completou as 11 consultas. O teste externo com acesso autorizado disponível também verificou HEAD em example.com com código HTTP 200. Todas as sondagens são feitas pelo usuário normal do aplicativo.

| Operação | Resultado e número de campos |
|---|---|
| cmd wifi status | Disponível, 6 |
| ip link | Disponível, 45 |
| ip addr | Disponível, 5 |
| ip route | Disponível, 1 |
| ip -6 route | Inconclusivo, 0 |
| ip -s link | Disponível, 90 |
| ip route show table all | Disponível, 35 |
| ip -6 route show table all | Disponível, 24 |
| dumpsys connectivity | Parcial, 1 |
| dumpsys netstats | Parcial, 3 |
| dumpsys wifi | Parcial, 6 |

Todas retornaram código 0. A consulta vazia não comprova ausência de IPv6. UID 0, UID 1000 e outros contextos continuam identificáveis quando fornecidos, mas não foram exercitados fisicamente. A perda do acesso durante Jogos foi exercitada por mudança de estado no coordenador em teste. O servidor compartilhado não foi desligado.

## Comparação exploratória de desempenho

Foram usados os dois APKs assinados, o mesmo emulador Android 16 x86_64 em sessão temporária, a mesma tela de 720 × 1560 pixels a 320 dpi e o Monitor em português. Após remover exclusivamente os dados de laboratório no emulador, a 0.1.0 foi instalada e em seguida atualizada para a 0.2.0. Sem sessões de monitoramento, histórico extenso ou widget fixado durante a comparação. A configuração inicial da 0.2.0 inclui leitura passiva dos contadores. Houve uma abertura preliminar por versão e três aberturas com o processo encerrado, em ordem fixa. Tempo de abertura vem de `am start -W -S` e do estado COLD. Após oito segundos em cada rodada, foram consultados `dumpsys meminfo` e `dumpsys gfxinfo`.

| Versão | Abertura 1 / 2 / 3 em ms | Mediana | PSS 1 / 2 / 3 em KiB | Mediana | RSS 1 / 2 / 3 em KiB | Mediana | Quadros lentos / desenhados |
|---|---|---:|---|---:|---|---:|---|
| 0.1.0 | 2101 / 2164 / 2297 | 2164 | 41661 / 42535 / 41530 | 41661 | 183552 / 184180 / 183252 | 183552 | 2/3, 3/3 e 3/3 |
| 0.2.0 | 1990 / 2275 / 2246 | 2246 | 45005 / 44704 / 42412 | 44704 | 188116 / 187704 / 185492 | 187704 | 14/17, 11/16 e 11/16 |

A mediana de abertura foi 82 ms maior (+3,8%). A mediana do PSS subiu 3.043 KiB, cerca de 2,97 MiB (+7,3%). O RSS subiu 4.152 KiB (+2,3%). As faixas de duração das duas versões se sobrepõem. Não há evidência suficiente para isolar o efeito de cada mudança. O tamanho do APK aumentou em 276.137 bytes (+2,8%).

As medidas vêm de uma amostra curta, sem randomização, no mesmo computador. PSS reparte páginas compartilhadas e RSS inclui as páginas residentes do processo. O número de quadros em um Monitor parado é pequeno e muda com a leitura local de contadores. A coluna de quadros lentos registra o contador do Android durante a abertura. Não representa uma taxa de atualização contínua. O ambiente emulado já tinha mostrado lentidão na inicialização com carga concorrente, inclusive avisos de falta de resposta de componentes do sistema. Essas leituras iniciais foram excluídas do ensaio com as duas versões. Não houve compilação Gradle simultânea à rodada comparativa.

### Navegação entre as abas

No mesmo emulador, com renderização por software SwiftShader, o contador do aplicativo foi zerado após a abertura. Em cada versão, o teste navegou três vezes de Monitor para Diagnóstico, Histórico, Configurações e de volta ao Monitor, com o mesmo intervalo entre toques. A coluna de quadros lentos corresponde a `Janky frames` do gfxinfo. As colunas de percentis representam tempos de renderização em milissegundos. Os dois APKs foram instalados em sequência, com uma nova instalação da 0.1.0 seguida da atualização sobre ela.

| Versão | Quadros lentos / total | Percentual | P50 | P90 | P95 | P99 | PSS após a sequência |
|---|---:|---:|---:|---:|---:|---:|---:|
| 0.1.0 | 136 / 511 | 26,61% | 34 | 57 | 69 | 125 | 47.334 KiB |
| 0.2.0 | 121 / 550 | 22,00% | 34 | 48 | 69 | 150 | 50.337 KiB |

Na 0.2.0 a proporção observada de quadros lentos foi 4,61 pontos percentuais menor. A mediana e o P95 ficaram iguais. O P99 passou de 125 para 150 ms. Em uma passagem exploratória anterior da 0.2.0, foram 129 de 563 quadros lentos (22,91%), P50 de 34 ms, P95 de 69 ms e P99 de 93 ms. Há variação mesmo repetindo a versão. As duas versões tiveram atrasos relevantes neste emulador. Os resultados não estabelecem que uma delas seja mais fluida no hardware dos Galaxy. Falta a medição de quadros e de consumo em aparelho físico.

## Decisões de implementação e limites

- **Coleta compartilhada.** O Monitor, Jogos, a janela e o widget usam o mesmo coordenador de sessão. O Monitor visível pode ler os contadores locais sem iniciar sondagens. Essa leitura pode ser desligada. As taxas automáticas são do aparelho inteiro. A central Shizuku mostra contadores da interface sob demanda. Não há atribuição do tráfego a um jogo ou ao processo do Nexus, nem medição de velocidade máxima de acesso à internet.
- **Gráficos.** A curva ao vivo prioriza a janela recente. A visualização ampliada permite consultar o restante e sobrepor métricas com unidades compatíveis. O comparativo usa barras lado a lado, valores e diferenças. Em dBm só há valores e diferença absoluta. A escala não converte ausência de dados em zero. Os períodos de pior resultado destacam observações. Não há nota única de estabilidade. Êxito exige cinco tentativas e P95 exige vinte sucessos. Veja os [critérios de medição](METRICAS.md).
- **Personalização.** A largura dos cartões de tráfego e a altura do gráfico são ajustáveis. Os demais cartões adaptam a altura ao conteúdo. Os controles centrais de sessão permanecem acessíveis. As cores da janela e dos gráficos são escolhidas entre opções predefinidas. O tema continua aceitando HEX.
- **Integrações.** Um único widget redimensionável atende três tamanhos. Métricas e cores são compartilhadas pelas instâncias e dependem da área que o launcher oferece. Fora de uma sessão, os valores anteriores levam o horário da leitura. O sistema pode reduzir a frequência de atualização e ocultar a janela flutuante. O serviço de primeiro plano é opcional e exige notificação disponível. O encerramento do processo não garante entrega de alerta naquele instante.
- **Wi-Fi.** A tela usa apenas a lista que o Android já produziu e que o usuário autorizou consultar. Ela pode estar vazia ou desatualizada. Não há busca periódica, contagem de uso real do canal ou persistência de identificadores. As consultas Shizuku permanecem independentes na central de compatibilidade.
- **Recuperação.** Mantida a retenção de até 100 registros, limitada pelo prazo escolhido. A sessão é limitada também a 12 mil pontos e até mil eventos adicionais. Uma interrupção pode perder a parte ainda não salva. A gravação periódica ocorre a cada 15 s, ou 60 s a partir de 600 pontos. Pausar ou marcar manualmente também pede uma gravação. Os dados recuperados são sinalizados no histórico.
- **Privacidade.** A exportação em JSON e CSV foi verificada por testes com dados identificáveis e marcadores. O compartilhamento usa o seletor do Android mediante ação explícita. Nenhum relatório foi enviado. Os testes não demonstram o comportamento de provedores ou aplicativos de terceiros.

## Roteiro de validação pendente nos dois Galaxy

As etapas abaixo são cenários de uso manual, fora da contagem JUnit. Executar com o aparelho disponível para interação, preservando a rede e os aplicativos em uso.

1. Abrir o Nexus uma vez. Conferir os dados antigos reconhecidos pelo proprietário, tema, preferências e detalhes de sessões. Verificar os quatro destinos, grade Bento e textos em português, alemão e inglês. Passar por tema claro, escuro, AMOLED e cores dinâmicas. Verificar com TalkBack, fonte ampliada, animações desativadas, paisagem, gestos e navegação de três botões conforme a configuração disponível.
2. Em uma sessão curta, confirmar um único fluxo com Monitor, widget, atalho do painel e janela. Validar o tamanho mínimo, expansão, rotação e bloqueio. Conferir o toque fora da janela e a visibilidade quando outro app a restringe. Testar Jogos, marcar e editar um evento e comparar as janelas de 10, 30 e 60 s com o relatório.
3. Durante mudanças naturais de rede, verificar Wi-Fi, móvel, VPN, Ethernet, portal cativo, ausência de internet e múltiplos SIMs quando aplicáveis. Manter a política de dados escolhida. Observar lacunas, trechos e transições de alerta sem duplicações. Conferir o analisador em ambientes com várias redes nas três bandas e com permissão ausente ou limitada.
4. Em ambiente autorizado de teste, verificar negação de acesso, perda real do servidor Shizuku e recuperação durante Jogos. Confirmar que os registros anteriores e as medições básicas persistem. Repetir em outros UIDs apenas se já disponíveis.
5. Validar notificações com som e vibração, silêncio programado, limites, pausa longa, restrições de bateria e recuperação após encerramento pelo sistema. Conferir exportação pelo seletor, revisar o arquivo local antes de decidir sobre qualquer compartilhamento e apagar somente artefatos descartáveis do ensaio.
6. Comparar consumo e fluidez em sessões equivalentes e repetidas, com e sem janela e widget. Registrar quadros lentos, memória, CPU, bateria e dados em condições térmicas e de rádio comparáveis. Verificar 60, 90 e 120 Hz quando efetivamente disponíveis. Esta entrega não certifica autonomia, ausência de impacto em jogos ou frequência sustentada de quadros.
