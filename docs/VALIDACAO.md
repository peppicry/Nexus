# Validação do Nexus 0.1.0

Ensaios realizados em 29 e 30 de dezembro de 2026. Projeto local sem publicação remota. O APK de entrega é a variante release sem depuração, com assinatura de desenvolvimento local, pacote `app.nexus`, versão 0.1.0, código 1. O projeto usa Gradle 9.7.1, JDK 21, API de compilação e alvo 37.

## Resultado de compilação

- O comando final `gradlew.bat --offline --no-daemon -PnexusTestSigning=true testDebugUnitTest assembleDebug assembleDebugAndroidTest assembleRelease lintDebug` terminou com BUILD SUCCESSFUL. Foram consideradas 138 tarefas Gradle. Isso não é uma contagem de testes.
- Lint debug terminou com zero erros e dois avisos. O recurso de idiomas por aplicativo e a constante de permissão de notificações são usados pelos sistemas com suporte correspondente. Os textos localizados continuam nos recursos normais do Android. A variante release também passou no lint vital.
- O verificador oficial apksigner confirmou a assinatura v2 e a correspondência do certificado entre os dois APKs locais. A verificação de alinhamento passou com `zipalign -c -P 16 4`. O manifesto indica minSdk 24, targetSdk 37 e lançamento em app.nexus.MainActivity.
- Arquivo `Nexus-0.1.0-teste.apk`, 10.001.550 bytes. A cópia foi comparada pelo SHA-256 com o produto do build.

## Conferência do APK entregue

O arquivo assinado de entrega foi instalado num novo emulador Android 16 temporário, aberto pelo launcher e usado no idioma português. Durante a inicialização a frio, o ambiente mostrou avisos de falta de resposta dos processos de sistema e System UI. Após aguardar, o mesmo processo do Nexus continuou ativo, com a rede validada. Abaixo estão verificações manuais adicionais, fora da contagem JUnit.

- Uma sessão TCP para example.com teve 45,388 s de duração, nove tentativas e nove sucessos. A média foi 86,19 ms, o jitter foi 36,86 ms e não houve interrupção observada. Os valores pertencem ao emulador naquele momento.
- A consulta por toque no gráfico ampliado selecionou o ponto de 71,62 ms em 15 s. O contraste do painel escuro foi conferido.
- No histórico, os relatórios JSON e CSV foram gravados pelo seletor do Android e lidos de volta. Os dois tinham a mesma duração e contagem. Host, porta, nome da interface, endereços e identificadores de Wi-Fi não apareceram nos valores exportados com as opções padrão.
- Uma segunda sessão permitiu conferir a comparação B menos A. O painel mostrou 59,81 ms e 86,19 ms, com diferença de +26,38 ms na média, e não calculou P95 por insuficiência de amostras.
- Após excluir os dois registros de teste com confirmação, o histórico indicou 0/0. O emulador foi encerrado sem manter o estado de teste.

## Testes unitários da última compilação

| Suíte | Passaram | Falharam | Ignorados |
|---|---:|---:|---:|
| MetricsTest | 45 | 0 | 0 |
| PrivacyTest | 19 | 0 | 0 |
| AdvancedTests | 14 | 0 | 0 |
| Total | 78 | 0 | 0 |

Estão incluídos média, mediana, extremos, P95, jitter, falhas, pausas, troca de trecho, lacunas, limites, 12.000 eventos no acumulador, conversão e reinício de contadores, distinção dos protocolos, validação de destino, sanitização JSON e CSV e interpretação dos campos Wi-Fi. Testes com estados de redes móveis, VPN, portal ou modo avião em memória verificam a lógica. Não comprovam a resposta de um modem físico. O teste de série longa mede a lógica do acumulador, sem benchmark gráfico.

## Execuções instrumentadas

A tabela inclui os ensaios durante o desenvolvimento e a validação do APK final no S24 Ultra. As repetições são preservadas para mostrar as falhas encontradas. Cada caso é uma execução de teste, não uma funcionalidade distinta. A contagem unitária acima inclui apenas a última rodada local.

| Ambiente e rodada | Iniciados | Aprovados | Reprovados | Interrompidos |
|---|---:|---:|---:|---:|
| Galaxy S24 Ultra, primeira suíte básica | 10 | 10 | 0 | 0 |
| Galaxy S24 Ultra, antes de o servidor confirmar a autorização | 2 | 0 | 2 | 0 |
| Galaxy S24 Ultra, APK de entrega e Shizuku autorizado | 3 | 3 | 0 | 0 |
| Galaxy S25 Ultra, primeira rodada | 10 | 9 | 1 | 0 |
| Galaxy S25 Ultra, segunda rodada | 10 | 9 | 1 | 0 |
| Galaxy S25 Ultra, última rodada | 12 | 11 | 0 | 1 |
| Emulador Android 16, primeira suíte | 10 | 10 | 0 | 0 |
| Emulador, alemão com fonte a 140% e tela estreita | 1 | 1 | 0 | 0 |
| Emulador em paisagem, primeira rodada | 1 | 0 | 1 | 0 |
| Emulador em paisagem após correção e testes de sessão | 4 | 4 | 0 | 0 |
| Emulador Android 16, última suíte básica | 10 | 10 | 0 | 0 |
| Total instrumentado | 73 | 67 | 5 | 1 |

**S24 Ultra, SM-S928B, Android 17 e One UI 9.** Houve inicialização a frio, navegação, teste local, DNS, conexão TCP, HTTPS, sequência completa, cancelamento manual, pausa e retomada, histórico e aparência. As duas tentativas de verificar o acesso privilegiado encontraram o gerenciador e serviço, porém o servidor devolveu `granted=false`. A asserção de autorização falhou antes dos comandos. Após a confirmação no diálogo oficial do Shizuku One 0.2.104, o Android registrou a permissão concedida. O Nexus mostrou o servidor e o UserService com UID 2000. O APK final foi instalado como atualização com preservação da permissão. O hash SHA-256 do APK no aparelho coincidiu com o arquivo de entrega.

### Validação do acesso autorizado no S24 Ultra

O teste instrumentado executou diretamente no APK de entrega. O Nexus permaneceu com UID próprio, separado do processo de leitura. As três verificações passaram.

| Teste | Evidência |
|---|---|
| Autorização e 11 leituras | O servidor respondeu `granted=true`. Servidor e leitor informaram UID 2000 (ADB Shell). As 11 operações retornaram código 0. A atualização manual descartou os resultados e a identidade anterior do leitor |
| Cancelamento e reconexão do leitor | O teste cancelou a consulta após identificar o leitor ativo. Depois de 1,8 s, o Nexus estava sem resultados antigos e sem UID de leitor, mantendo a autorização. Uma nova consulta vinculou o leitor novamente com UID 2000 e obteve 11 retornos de código 0 |
| Diagnóstico público com permissão elevada disponível | Conectividade local, DNS, conexão TCP e HTTPS em Wi-Fi não tarifado passaram. A resposta HTTPS de example.com foi 200. As sondagens continuaram nas APIs públicas |

A verificação de recuperação atuou no cliente Nexus. Não houve reinício do servidor compartilhado, troca do método do Shizuku One, revogação de permissões ou alteração de rede. Permanecem pendentes o comportamento durante a morte real do Binder, a revogação e as modalidades System e Root. O aviso inicial de confirmação não identifica sozinho a causa da falha anterior. O teste confirmado é a evidência do acesso posterior.

**S25 Ultra, SM-S938B, Android 17 e One UI 9.** A primeira rodada não encontrou a hierarquia Compose durante a mudança de aparência. A segunda passou nesse teste, mas perdeu o acesso ao botão de diagnóstico completo. Na rodada mais recente passaram os dez casos básicos e a sequência de estados de rede controlada. A instrumentação foi encerrada durante o teste de visibilidade após a percepção de aberturas repetidas no aparelho. O Android registrou FORCE STOP às 23h23min35s. O runner emitiu “Process crashed” no mesmo instante. Isso foi contabilizado como interrupção. O caso de visibilidade passou no emulador. Não foi identificada uma exceção do aplicativo no buffer de falhas consultado.

**Emulador.** Sem gerenciador Shizuku, a suíte confirmou funcionamento básico. A primeira verificação de paisagem encontrou um controle lateral com estado ligado em vez de aba selecionada. Após corrigir a semântica, a navegação passou. O serviço de primeiro plano foi mantido ao sair da Activity e encerrado pela ação da notificação. Esse cenário foi exercitado com notificações autorizadas apenas no emulador temporário. A interface em inglês foi conferida em tema claro, a alemã com fonte ampliada, a portuguesa em paisagem e nos Galaxy. Durante a primeira carga do emulador houve um aviso de falta de resposta da interface do sistema Android. A rodada básica seguinte foi concluída.

Os testes de sondagem externa usaram `example.com:443` em Wi-Fi não tarifado. Os testes de HTTPS verificaram handshake, primeiro byte e resposta HTTP bem-sucedida. Nenhum resultado é garantia para outro destino, link, rede ou aparelho. Os primeiros testes nos dois Galaxy usaram builds de depuração. A rodada adicional com o arquivo final sem depuração foi restrita ao S24 Ultra. O S25 Ultra não participou dessa rodada.

## Verificação adicional dos comandos

A verificação externa por **ADB Shell UID 2000** foi feita em cada Galaxy. O utilitário [ReadCheck.java](../tools/ReadCheck.java) encaminha as linhas do ADB diretamente ao mesmo interpretador Kotlin compilado para o Nexus. O processo imprime apenas estado, código e contagem. Os dois aparelhos produziram as contagens abaixo na rodada final. Não houve gravação dos dumps. Esta verificação suplementar fica fora da contagem JUnit. No S24 Ultra, o ensaio independente dentro do Nexus pelo Shizuku reproduziu os mesmos códigos e quantidades de campos da coluna do S24 em todas as linhas. No S25 Ultra os números são apenas de ADB externo.

| Comando | Código | Campos no S24 | Campos no S25 | Resultado |
|---|---:|---:|---:|---|
| cmd wifi status | 0 | 6 | 6 | Interpretado |
| ip link | 0 | 45 | 45 | Interpretado |
| ip addr | 0 | 5 | 5 | Famílias por interface |
| ip route | 0 | 1 | 1 | Interpretado |
| ip -6 route | 0 | 0 | 0 | Inconclusivo, saída vazia |
| ip -s link | 0 | 90 | 90 | RX e TX por interface |
| ip route show table all | 0 | 35 | 35 | Interpretado |
| ip -6 route show table all | 0 | 24 | 24 | Interpretado |
| dumpsys connectivity | 0 | 1 | 1 | Parcial, seção padrão |
| dumpsys netstats | 0 | 3 | 3 | Parcial, seções |
| dumpsys wifi | 0 | 6 | 6 | Parcial, mWifiInfo |

A primeira análise do status de Wi-Fi encontrou um único campo. O formato efetivo incluía unidades coladas aos números, sufixos de padrão como 11be e campos separados de velocidade máxima suportada. O interpretador foi corrigido e duas regressões automatizadas foram acrescentadas. O segundo ensaio reconheceu os seis campos. A tabela principal IPv6 vazia não indicou ausência de IPv6. Em tabelas adicionais apareceram 24 rotas.

## Limites e roteiro físico restante

| Cenário | Procedimento sugerido em ambiente de teste | Critério de aceite |
|---|---|---|
| Wi-Fi, móvel e VPN | Com autorização para alternar redes, testar Wi-Fi A, Wi-Fi B, móvel e VPN com a preferência de dados desligada e ligada | Quando o Android sinalizar a troca, separar trechos e impedir novas sondagens nos transportes sem autorização. Não somar deltas entre redes |
| Portal, perda de acesso e modo avião | Usar redes de teste conhecidas, incluindo rede local sem validação, portal e retorno da internet | Sem nota conclusiva, eventos separados, retomada conforme preferência |
| IPv4, IPv6 e DNS privado | Usar redes controladas de uma família por vez, dupla pilha e resolvedor privado | Distinguir estado do link, família da resposta, resolução ausente e falha de rota |
| Falhas de servidor | Em servidor de teste próprio, usar nome sem registro, porta recusada, timeout, certificado inválido e HEAD 405 | Classificar cada etapa, preservar validação TLS, verificar cancelamento e ausência de novas conexões |
| Shizuku | Ensaiar revogação, parada real e reinício somente quando autorizados | Limpar leituras antigas ao perder acesso, preservar o monitor básico e conferir UserService em System e Root quando disponíveis |
| Histórico | Comparar duas sessões com o mesmo destino e outras com protocolos diferentes. Exportar pelo seletor, revisar os arquivos e testar exclusão e retenção em base descartável | Deltas corretos, aviso de comparação limitada, campos privados ausentes, exclusão apenas do conjunto escolhido |
| Acessibilidade e bateria | Testar TalkBack real, paisagem durante medição, 200% de fonte, bateria adaptativa, tela apagada, notificações recusadas e sessão longa | Ações alcançáveis e nomeadas, lacunas visíveis, consumo medido e encerramento efetivo |

Continuam sem validação integral as estatísticas específicas de retransmissões e roaming, os eventos históricos de desconexão do fabricante, a classificação de todas as interfaces virtuais e a atribuição por SIM. A velocidade real da internet não é inferida. O app não mede vazão por transferência de grandes arquivos. A persistência de uma sessão em andamento após encerramento forçado do processo não é oferecida.
