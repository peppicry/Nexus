# Validação do Nexus 0.2.1

Em 31 de dezembro de 2026, a revisão partiu da 0.2.0. O identificador segue como `app.nexus`. A versão interna passou de 2 para 3. A distribuição local usa o certificado de desenvolvimento do projeto. Antes de adotar outra chave para distribuição, considere que o Android exige continuidade de assinatura para uma atualização no lugar.

## Verificações da compilação entregue

| Verificação | Resultado |
|---|---|
| Gradle offline | `assembleRelease`, `assembleDebug` e `assembleDebugAndroidTest` concluídos |
| Testes locais | 117 aprovados em 8 suítes XML, sem falhas, erros ou casos ignorados |
| Instrumentação | 37 casos aprovados na suíte principal e 5 execuções aprovadas do roteiro de interface |
| Lint | 0 erros, 5 avisos já presentes na 0.2.0 |
| APK | Assinatura v2 verificada, certificado igual ao da 0.2.0, manifesto com as mesmas permissões e `zipalign -c -P 16 4` aprovado |
| Textos | 364 chaves em cada um dos três idiomas, sem ausências ou repetições |

O total da rodada final é de **159 execuções aprovadas, 0 reprovadas**, correspondentes a 155 métodos de teste distintos. A rotina de interface é o mesmo método executado em cinco configurações. Compilações intermediárias, repetições durante o desenvolvimento e a preparação da instalação anterior ficam fora da soma.

| Cenário do emulador a 320 dpi | Verificações |
|---|---|
| Português, escuro, 720 × 1560 | Monitor, detalhes, diagnóstico completo, histórico, configurações, execução, pausa, retomada, gráfico, relatório e troca de métrica |
| Português, claro, 720 × 1560 | Quatro telas e cartão de rede expandido |
| Alemão, AMOLED, 640 × 1440 | Fonte em 135%, animações do Nexus desativadas, busca curta e quebra dos controles |
| Inglês, claro, 1560 × 720 | Cores dinâmicas solicitadas, navegação lateral, botão de início e dois atalhos visíveis sem rolagem |
| Inglês, escuro, 1820 × 1300 | Janela ampla, organização em colunas e navegação lateral |

A suíte principal durou 267,869 s. A leitura pública encontrou conexão Wi-Fi validada, contadores de tráfego acessíveis e resultados positivos nas quatro etapas. O histórico acumulado do laboratório nessa etapa tinha 21 registros e 68 pontos. Esses dados são exclusivos do emulador.

Na chamada manual, o teste exige que a mensagem do GitHub apareça sem uma segunda rolagem. Em paisagem, as asserções de visibilidade usam `-e split yes`. Os demais cenários combinam a travessia das telas com inspeção das imagens. A revisão não mede fluidez em hardware físico.

O lint sinalizou três usos da constante de permissão de notificações, o atributo `localeConfig` no manifesto e uma sugestão de simplificação do layout de widget. A revisão não introduziu filtros por fabricante, modelo, firmware ou versão.

O SHA-256 do APK instalado no emulador corresponde ao do arquivo local. A [beta no GitHub](https://github.com/peppicry/Nexus/releases/tag/v0.2.1) usa o mesmo arquivo de teste `entrega/Nexus-0.2.1-teste.apk` com o nome `Nexus-0.2.1-beta.apk`. O arquivo `SHA256SUMS.txt` acompanha a beta.

| Material | SHA-256 |
|---|---|
| APK de teste | `A7B7D0A2BDD7018AAE2847221927AE339652F006EF9EA357333DD24902AECE4E` |
| Certificado do assinante | `1EDC21777D4F558CA6E0D7DA9D4720063535D76645F8A8AE3BE1FB5F254A93ED` |

## Cobertura

- Os testes locais cobrem métricas, alertas, séries, perfis, privacidade, análise dos dados Wi-Fi e interpretação das leituras avançadas. A suíte `ReleaseTest` inclui 13 casos para comparação numérica de versões, indisponibilidade, JSON inválido, rascunhos, pré-lançamentos, endereço fixo, erros e política de rede.
- O ambiente instrumentado foi uma instância descartável de Android 16 com SwiftShader. A instalação exercitada é do tipo release, com o APK de instrumentação assinado com o mesmo certificado. Não houve instalação nem execução em aparelhos físicos nesta rodada.
- O roteiro inclui os quatro destinos, sessão e pausa, permissões de notificação no laboratório, testes individuais e sequência completa, cancelamento, recuperação do banco, editor e arraste, Jogos, marcação e edição, relatório, comparação, gráfico, seleção por toque, zoom, busca, limpeza e filtros. O teste de widgets e atalhos cobre os formatos, o registro e comandos. O uso pelo launcher e pelo painel do sistema depende de validação manual.
- As capturas de laboratório registram valores efetivamente observados no emulador. Os números não estimam o desempenho de uma rede doméstica nem dos Galaxy.

## Como repetir no laboratório

Com o JDK, SDK e cache local descritos no [README](../README.md), execute o Gradle na raiz.

```powershell
.\gradlew.bat --offline --no-daemon --max-workers=2 -PnexusTestSigning=true assembleDebugAndroidTest assembleRelease testDebugUnitTest assembleDebug lintDebug
```

Em uma instalação descartável de testes, use o serial real do emulador na variável `$avd`. As rotinas abaixo criam sessões, usam o destino de teste, consultam o GitHub e, com a opção de captura, gravam imagens da tela inteira no diretório de arquivos externos do Nexus. A expectativa `-e unpublished yes` reproduz o cenário do repositório privado desta versão. Retire essa expectativa se uma release já estiver disponível.

```powershell
adb -s $avd install -r app/build/outputs/apk/release/app-release.apk
adb -s $avd install -r -t app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk
adb -s $avd shell pm grant app.nexus android.permission.POST_NOTIFICATIONS
$runner = 'app.nexus.test/androidx.test.runner.AndroidJUnitRunner'
$tests = 'app.nexus.StorageTest,app.nexus.SessionTest,app.nexus.NexusTest,app.nexus.EvolutionTest,app.nexus.FieldTest,app.nexus.InteractionTest,app.nexus.RefinementTest#clearHistorySearch,app.nexus.RefinementTest#noAutomaticCheckOnSettings,app.nexus.RefinementTest#manualReleaseCheck,app.nexus.RefinementTest#probeHeadingOpensSettingsWithoutStarting'
adb -s $avd shell am instrument -w -e class $tests -e background yes -e capture yes -e github yes -e unpublished yes $runner
adb -s $avd shell am instrument -w -e class 'app.nexus.RefinementTest#reviewLayout' -e theme DARK -e capture yes -e probe yes $runner
```

## Ajustes feitos durante os testes

- As primeiras capturas mostraram o seletor de métricas e os filtros de protocolo parcialmente visíveis em janelas estreitas. O seletor passou a oferecer um menu compacto e os filtros quebram de linha. Uma colisão entre o nome da amostra e a propriedade de seleção do Compose foi corrigida durante a compilação.
- A resposta da verificação manual agora entra na área visível ao terminar a consulta. O teste final verifica esse comportamento sem rolar a tela depois do toque.
- A segunda seção do Monitor foi revista para reunir destino, protocolo, intervalo e tempo limite, com controles distintos para iniciar, pausar, retomar, encerrar e descartar. A confirmação de descarte foi mantida. O atalho de evento aceita marcação imediata e abre a escolha de tipo pela seta.
- O primeiro teste em paisagem exibiu o início da sessão abaixo da área visível. O Monitor foi ajustado para distribuir os dois primeiros cartões em colunas quando há largura e pouca altura.
- Na preparação do emulador com 0.2.0 houve um aviso de falta de resposta da interface do sistema Android. A interface se recuperou depois de aguardar. O aviso identificava o System UI. Não permite atribuir a causa ao Nexus.

## Atualização no lugar

A instalação 0.2.0 foi configurada para tema escuro em português. Uma sessão TCP gravada no emulador gerou um registro com cinco pontos. A instalação da primeira compilação 0.2.1 com `adb install -r` conservou o tema, o idioma e o histórico. Antes e depois, o teste de leitura registrou `preferences=OK schema=2 records=1 points=5`. O modo escuro foi observado na tela de atualização. O APK final também foi instalado por cima no mesmo emulador. O esquema e os arquivos de persistência não mudaram nesta versão. O teste de migração do esquema original da 0.1.0 permanece em `StorageTest`.

## Consulta de atualização

Durante os testes, antes da publicação da beta, a consulta sem autenticação ao repositório privado resultou na mensagem de ausência de versão pública. Os estados de versão nova e atual foram verificados por testes unitários de respostas controladas. A verificação do aplicativo consulta apenas versões estáveis. A comparação usa o campo `tag_name` da [API de releases do GitHub](https://docs.github.com/en/rest/releases/releases#get-the-latest-release). O botão abre a página oficial após nova ação do usuário.

## Limites e próximos testes físicos

1. Em cada Galaxy, registrar a versão instalada, os registros e o tema antes da atualização. Instalar no lugar com a mesma chave e conferir a permanência dos dados. Repetir em Android 17 e One UI 9 quando disponíveis.
2. Conferir os controles do Monitor em retrato e paisagem, com fonte ampliada, TalkBack, gestos e navegação de três botões. Verificar os marcadores e a janela flutuante em outro aplicativo autorizado.
3. Revalidar o Shizuku no S24 e no S25 com permissão efetiva. As três rotinas de `AccessTest` ficaram fora desta rodada por exigirem o serviço autorizado. Cobrir perda e retomada do serviço sem interromper a sessão pública.
4. Exercitar a troca entre Wi-Fi e rede móvel, portal cativo, permissão recusada, atalhos, widget e comportamento das notificações na One UI. Medir bateria, memória e quadros em hardware real antes de afirmar ganho de desempenho.
5. Quando houver versão estável mais nova, conferir a detecção de uma versão pública mais nova em uma versão anterior do app que já tenha o botão de atualização, além do encaminhamento ao GitHub.
