<img src="docs/icon.png" width="80" height="80" alt="Ícone do Nexus">

# Nexus · 0.2.1 Beta

[**Baixar o APK da beta**](https://github.com/peppicry/Nexus/releases/download/v0.2.1/Nexus-0.2.1-beta.apk) · [Notas da versão](https://github.com/peppicry/Nexus/releases/tag/v0.2.1) · [SHA-256](https://github.com/peppicry/Nexus/releases/download/v0.2.1/SHA256SUMS.txt)

Aplicativo Android independente de monitoramento e diagnóstico de rede. O Monitor começa em modo básico. É possível abrir o app, consultar a rede, revisar o histórico e configurar os testes sem o Shizuku.

## Uso

1. **Monitor** mostra a rede padrão, validação do Android, transporte, DNS privado, endereçamento, rádio e rotas. No cartão de monitoramento, toque no destino ou no protocolo para editar as sondagens. Os atalhos Jogos e Flutuante ficam abaixo do botão de iniciar. Durante a sessão, toque na bandeira para registrar um evento imediatamente ou na seta para escolher o tipo. Abra o cartão de rede para ver o rádio e as rotas. A combinação inicial é TCP para `example.com:443`, intervalo de 5 s e tempo limite de 5 s. As sondagens só começam por ação explícita. A leitura opcional de tráfego na tela visível usa contadores locais. Use a grade no cabeçalho para organizar cartões, gráficos e indicadores. Jogos e Monitor flutuante compartilham a sessão.
2. **Diagnóstico** executa conectividade, DNS, conexão TCP e HTTPS separadamente ou em sequência. Os cartões mostram o último resultado e levam aos detalhes. O analisador Wi-Fi consulta os resultados que o Android já disponibilizou. No teste completo, é possível interromper uma etapa ou o conjunto.
3. **Histórico** lista sessões encerradas e testes. Toque no cartão para ver os dados de um registro. Pressione e segure ou use Selecionar para comparar dois registros, incluindo sessões de redes diferentes ou etapas de diagnósticos. A diferença exibida é B menos A. O menu da seleção permite exportar ou excluir vários registros. O campo de busca e os filtros de protocolo ficam no topo. O ícone de ajustes reúne período, conexão, resultado e ordenação.
4. **Configurações** reúne tema, cor personalizada em HEX, animação, vibração, marcadores de gráfico, limites da sessão, acesso, privacidade e licenças. Também inclui o editor, Jogos, alertas, janela flutuante e widget. Toque no indicador do Monitor para abrir a central de compatibilidade. A verificação manual de atualizações fica acima de Sobre.

Dados móveis, redes tarifadas, VPN ou transporte de custo incerto exigem autorização explícita nas preferências de medição. O diagnóstico local continua disponível. Um portal cativo suspende os testes externos. Sem permissão para notificações, o app informa a limitação e pausa as medições ao ir para segundo plano.

## Atualizações

Toque em **Configurações → Verificar atualizações**. O Nexus consulta a [última versão estável do GitHub](https://docs.github.com/en/rest/releases/releases#get-the-latest-release) de [peppicry/Nexus](https://github.com/peppicry/Nexus/releases). Quando a versão publicada é mais recente, **Ver versão no GitHub** abre a página oficial. A instalação é manual. Não há consultas ao iniciar o aplicativo ou ao abrir os ajustes.

A consulta ignora pré-lançamentos. Enquanto houver apenas versões beta, o aplicativo pode indicar que não há versão pública disponível. Para instalar uma beta, use o link do APK no início desta página. A verificação nunca condiciona o uso do app.

## Instalação da beta

O arquivo `Nexus-0.2.1-beta.apk` é uma compilação sem depuração, com a mesma assinatura de desenvolvimento das versões de teste anteriores. O pacote é `app.nexus`. Para conferir o download, compare o SHA-256 do arquivo com o valor em `SHA256SUMS.txt`.

### Atualização a partir da 0.1.0 ou 0.2.0

Instale o APK sobre o anterior, sem desinstalar nem limpar os dados. O sistema verifica a assinatura. O Nexus mantém `sessions.db` e `nexus.preferences_pb`. Na passagem da 0.1.0, o SQLite acrescenta uma tabela de recuperação e preenche o resumo de cada registro antigo usando as próprias amostras. A 0.2.1 reutiliza o esquema 2 da 0.2.0 sem migração adicional. O aplicativo não inicia uma sessão automaticamente após uma interrupção.

Leia o [changelog e guia das novidades](CHANGELOG.md) e o [relatório de testes da 0.2.1](docs/VALIDACAO-0.2.1.md).

## Compilação

Use o Gradle Wrapper 9.7.1, JDK 21, SDK instalado para API 37 e Build Tools 37.0.0. O código Kotlin/JVM usa alvo 17. O plugin Android é 9.5.3 com Compose Compiler 2.4.21. O catálogo de dependências está em [app/build.gradle.kts](app/build.gradle.kts). O módulo Material 3 Ripple 1.5.0 declara `minSdkVersion=24` no próprio AAR. Esse é o piso de instalação da dependência. As funcionalidades são decididas pelas capacidades encontradas.

No PowerShell, com `JAVA_HOME` e `ANDROID_HOME` definidos, execute na raiz do projeto.

```powershell
.\gradlew.bat --no-daemon testDebugUnitTest lintDebug assembleDebug assembleDebugAndroidTest
.\gradlew.bat --no-daemon -PnexusTestSigning=true assembleRelease
```

O último comando produz um APK sem depuração, assinado para testes locais. Sem o parâmetro, a variante de release fica sem chave configurada. O modo offline pode ser usado com o cache completo. Para instrumentação em um ambiente de teste isolado com o destino padrão permitido, instale os dois APKs debug e execute a classe de interface.

```powershell
adb shell am instrument -w -e class app.nexus.NexusTest app.nexus.test/androidx.test.runner.AndroidJUnitRunner
```

As classes `StorageTest`, `InteractionTest` e `EvolutionTest` exercitam persistência, recuperação, editor, Jogos, controle de sessão e interface em instalação de laboratório. `FieldTest` verifica as leituras públicas sem abrir a Activity. A classe `AccessTest` requer a opção de instrumentação `-e privileged yes` e autorização real anterior no gerenciador Shizuku. Ela verifica a leitura, o cancelamento, a nova vinculação do leitor e as sondagens públicas em Wi-Fi não tarifado. O teste não altera o modo salvo no DataStore. A classe `SessionTest` possui um caso de notificação que usa `-e background yes` com as notificações permitidas. Em `NexusTest`, as capturas são opcionais com `-e screens yes`. `RefinementTest` cobre busca, filtros e a consulta de versões. O teste externo exige `-e github yes`. A opção `-e capture yes` ativa capturas adicionais de tela inteira em `RefinementTest` e `-e probe yes` aciona uma sessão e um diagnóstico nessa rotina. Reserve as capturas para o emulador sem dados pessoais. A suíte cria registros e altera preferências temporariamente. Prefira uma instalação de testes.

## Telas da versão 0.2.1

| Monitor | Diagnóstico | Histórico |
|---|---|---|
| ![Monitor](docs/telas/021-monitor.png) | ![Diagnóstico](docs/telas/021-diagnostico.png) | ![Histórico](docs/telas/021-historico.png) |

| Relatório de estabilidade | Ajustes rápidos | Atualizações |
|---|---|---|
| ![Relatório](docs/telas/021-relatorio.png) | ![Configurações](docs/telas/021-configuracoes.png) | ![Verificação manual](docs/telas/021-atualizacao.png) |

Veja também o [tema claro](docs/telas/021-claro.png), os controles [em andamento](docs/telas/021-ativo.png) e [em pausa](docs/telas/021-pausa.png) e o [gráfico em sessão](docs/telas/021-grafico.png). Confira as variações em [paisagem](docs/telas/021-paisagem.png), em [AMOLED com texto grande](docs/telas/021-amoled.png) e em [janela larga](docs/telas/021-tablet.png). As capturas usam o emulador Android 16. Os valores observados representam apenas as respectivas sessões.

## Organização

| Diretório dentro de app/src/main/java/app/nexus | Responsabilidade |
|---|---|
| core | Modelos, definições das métricas, validação de destinos e política de dados |
| net | Rede ativa, instantâneos, DNS, TCP e HTTPS vinculados por Network, consulta manual de releases |
| session | Sessão, pausas, sequência de diagnóstico e notificação em primeiro plano |
| access | Cliente Shizuku, serviço Binder, operações e interpretadores |
| data | Preferências DataStore, SQLite, retenção e exportação |
| surface | Integrações do Android, widget redimensionável, atalhos e janela flutuante |
| ui | Tema Expressive, componentes, navegação e quatro telas |

A Activity usa um ViewModel e um coordenador de escopo de processo para compartilhar sessões com o serviço. Mudanças de aba preservam estado de tela. Não há servidor do Nexus, chave de API, telemetria, login ou dependência de outro projeto local.

## Documentos

- [Métricas, métodos e interpretação](docs/METRICAS.md)
- [Compatibilidade e integração com Shizuku](docs/COMPATIBILIDADE.md)
- [Permissões e privacidade](docs/PRIVACIDADE.md)
- [Validação e limitações da 0.2.1](docs/VALIDACAO-0.2.1.md)
- [Histórico de validação da 0.2.0](docs/VALIDACAO-0.2.0.md)
- [Referência histórica de testes da 0.1.0](docs/VALIDACAO.md)
- [Referências e atribuições](NOTICE.md)
