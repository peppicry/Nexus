# Origem dos componentes

O Nexus é independente. O design parte do modo Expressive de [Spectra por peppicry](https://github.com/peppicry/Spectra), sob [Apache License 2.0](app/src/main/assets/Apache-2.0.txt). A cópia consultada está no commit `7eacff5c57d36de232315989b7c3420e8e41c3d9`. As nove referências de interface consultadas para a 0.1.0 tinham os mesmos identificadores de conteúdo do checkout local. Para a 0.2.0, foram conferidos de novo os identificadores dos arquivos ExpressiveSettings.kt, ExpressiveHome.kt, ExpressiveSurfaces.kt, Expressive.kt e FloatingNavigation.kt no repositório remoto. Os cinco coincidiram com os do commit local. Não há módulo do Spectra no build do Nexus.

| Referência do Spectra | Aplicação ao Nexus |
|---|---|
| Expressive.kt e Theme.kt | Adaptados para o tema único, paleta azul e ciano, silhuetas MaterialShapes, Morph, pesos e animações espaciais |
| FloatingNavigation.kt | Adaptado para os quatro destinos, com a mesma medida do maior rótulo, indicador móvel, largura máxima de 428 dp e células de 50 dp |
| Navigation.kt e ExpressiveHomeBar.kt | Reimplementação do cabeçalho com nome, indicador e passagem para barra lateral |
| ExpressiveSurfaces.kt e Shared.kt | Painéis, menus tonais, diálogos e feedback em componentes específicos do Nexus |
| Home.kt e ExpressiveHome.kt | Cartões tonais, pares de métricas em grade e hierarquia tipográfica |
| Settings.kt, ExpressiveSettings.kt e DesignPicker.kt | Atalhos em grade, seleção e detalhes adaptáveis. Apenas o modo Expressive é oferecido |
| ShizukuSession.kt | Recuperação do registro de cliente Binder adaptada para autorização e leitura |
| res/drawable/ic_* | Pictogramas monocromáticos da referência, com desenhos adicionais próprios de monitor, Wi-Fi, rede móvel, Ethernet, Jogos, alertas, janela, grade, alça, marcadores, download e upload |
| gradlew, gradlew.bat e gradle/wrapper | Gradle Wrapper da distribuição 9.7.1, Apache License 2.0 |

O símbolo de pontos em forma de N, o ícone adaptativo, as telas de monitoramento e os gráficos foram feitos para o Nexus. As alterações aos arquivos diretamente derivados estão assinaladas no código. A licença Apache também acompanha o APK. Esta atribuição não escolhe uma licença de distribuição para o restante do projeto.

Dependências principais sob Apache License 2.0 incluem [AndroidX](https://android.googlesource.com/platform/frameworks/support/), [Kotlin](https://github.com/JetBrains/kotlin), [kotlinx.coroutines](https://github.com/Kotlin/kotlinx.coroutines), [Shizuku API](https://github.com/RikkaApps/Shizuku-API) e [Gradle](https://github.com/gradle/gradle). JUnit 4 é dependência de testes sob EPL 1.0.
