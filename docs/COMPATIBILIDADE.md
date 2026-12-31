# Compatibilidade e Shizuku

## Matriz funcional

| Capacidade | APIs do Android | Com autorização Shizuku |
|---|---|---|
| Inicialização, temas, histórico, exportação | Independentes | Iguais |
| Estado da conexão, VPN, portal e validação | ConnectivityManager, NetworkCapabilities e NetworkCallback | Reconhecimento adicional de seção de rede padrão no serviço de conectividade |
| IP, gateways, DNS e MTU | LinkProperties, NetworkInterface quando disponível | Inspeção de interfaces e rotas de outras tabelas |
| Wi-Fi | WifiInfo e resultado recente correspondente para largura do canal | status do Wi-Fi e campos reconhecidos de mWifiInfo |
| Tecnologia e sinal móvel | TelephonyManager e SignalStrength, se disponíveis | Nenhuma tentativa de extrair identificadores de SIM |
| Taxas e volume ao vivo | TrafficStats de todo o aparelho | Contadores acumulados adicionais e instantâneos por interface, sem misturar com a série pública |
| DNS, TCP e HTTPS | Mesmo destino e rede vinculada | Nenhum redirecionamento para o UID elevado |
| Tráfego por aplicativo | Não solicitado | Não são coletados históricos individuais de aplicativos |

O [NetworkStatsManager](https://developer.android.com/reference/android/app/usage/NetworkStatsManager) agrega intervalos e pode exigir autorização de acesso ao uso para consultas amplas. Ele não é usado para taxa instantânea. O Nexus prioriza o escopo do aparelho de [TrafficStats](https://developer.android.com/reference/android/net/TrafficStats) sem acesso ao histórico de outros aplicativos.

## Ciclo de vida do acesso

Em Configurações → Compatibilidade, ative Usar Shizuku. Se o gerenciador estiver presente, mas o Binder estiver indisponível, inicie o serviço pelo gerenciador. Autorizar usa o fluxo do próprio Shizuku. Atualizar consulta novamente a autorização. Reconectar também tenta restaurar um registro de cliente que deixou de existir em um serviço vivo. Um novo Binder entregue pelo provedor padrão desencadeia atualização. O app não inicia o servidor por conta própria.

A central informa o UID do próprio Nexus, o do servidor autorizado e, após vincular o UserService, o UID efetivo do processo leitor. Os rótulos são 2000 para ADB Shell, 1000 para System, 0 para Root e o número observado nos outros casos. Nenhum número é usado para conceder uma funcionalidade. A presença do gerenciador não comprova serviço ativo. O Binder responder não comprova autorização. A autorização não comprova o acesso a um comando.

A atualização de leituras adicionais é manual e sequencial. O Nexus liga o serviço somente para essa tarefa e o desvincula ao final. O Binder recebe apenas o índice de uma operação conhecida. Nenhum texto de host ou argumento digitado vai para esse processo. O executável em /system/bin precisa existir e permitir execução. Não há shell interativo. O processo tem prazo de 8 s, limite de 12 milhões de caracteres e resposta limitada a 160 campos. O cliente também limita as esperas Binder. Ao perder o serviço ou mudar a rede, a central invalida a leitura. A sessão pública e o histórico continuam disponíveis.

## Confirmação da 0.1.0 em aparelho físico

No Galaxy S24 Ultra, com Android 17 e One UI 9, o Shizuku One 0.2.104 concedeu acesso após a decisão do usuário. O APK de entrega viu UID 2000 no servidor e no leitor. O teste de cancelamento e nova vinculação do leitor passou. Entre as 11 consultas, sete retornaram campos reconhecidos, três tiveram leitura parcial e uma teve resultado inconclusivo. Os detalhes estão no [relatório de validação](VALIDACAO.md).

## Nova verificação na 0.2.0

A camada de leitura e os 11 comandos foram preservados. O coordenador observa o estado do Binder durante a sessão comum e Jogos. A mudança no acesso deixa um marcador na linha do tempo, quando o modo avançado está ativado. A perda do Binder invalida as leituras e o UID do leitor. O retorno do serviço permite refazer a consulta manual sem executar dumps no ciclo dos gráficos.

O APK assinado foi instalado sobre a 0.1.0 nos dois aparelhos. No S24 Ultra, o servidor e o leitor responderam como UID 2000, inclusive após cancelamento e nova vinculação. No S25 Ultra foram usados os recursos públicos. Os resultados da rodada atual estão no [relatório da 0.2.0](VALIDACAO-0.2.0.md).

## Consultas investigadas

| Comando | Campos utilizados e limites |
|---|---|
| `cmd wifi status` | RSSI, frequência, padrão e velocidades do link quando os rótulos e números são reconhecidos |
| `dumpsys wifi` | Apenas trecho mWifiInfo reconhecível. Eventos e contagens de roaming, retransmissões e desconexões de fabricante não são inferidos de palavras soltas |
| `dumpsys connectivity` | Reconhecimento da seção de rede ativa. Estado e validação no Monitor continuam vindos das APIs públicas |
| `dumpsys netstats` | Presença de seções conhecidas. Não extrai conversas, nomes de apps ou estatísticas por UID |
| `ip link` | Interface, MTU, estado e tipo de enlace visíveis. Uma referência a outra interface sinaliza empilhamento, sem classificar todas as interfaces virtuais |
| `ip addr` | Presença de IPv4 e IPv6 por interface sem armazenar os endereços lidos |
| `ip -s link` | RX e TX, nessa ordem de colunas, bytes, pacotes, erros e descartes. Descartes locais não representam perda ao longo da rota |
| `ip route` e `ip -6 route` | Rotas visíveis na tabela consultada. Saída vazia com retorno 0 é inconclusiva |
| `ip route show table all` e `ip -6 route show table all` | Prefixos, gateways e interfaces reconhecidos em todas as tabelas acessíveis. Uma linha não determina a rota efetiva de uma conexão específica |

Em caso de recusa, falha do processo, timeout, linha não reconhecida ou limites de saída, a central informa o estado observado. Leituras parciais não substituem dados do Android.

## Dependências de plataforma

| Contexto | Consequência possível |
|---|---|
| API 24 como piso do Material 3 Ripple | Requisito declarado pela biblioteca incluída no APK. A instalação é resolvida pelo Android |
| DNS privado nas APIs a partir de 28 | Sem o método, valor desconhecido |
| DnsResolver, MTU do link e taxas Wi-Fi direcionais a partir de 29 | Sem a API, resolução por Network, tentativa de MTU pela interface e taxas desconhecidas. A chamada síncrona de resolução legada pode terminar no sistema após o cancelamento, sem disparar o TCP |
| Padrão Wi-Fi público nos sistemas que expõem WifiInfo.getWifiStandard | Sem o campo, padrão desconhecido. O rádio e outros campos continuam independentes |
| Cores dinâmicas em sistemas com os recursos de cor do Android | Sem recurso utilizável, a paleta local continua disponível |
| Permissão de notificação e idiomas por app em Android 13 e posteriores | A recusa não impede o modo em primeiro plano. Os recursos de idioma também acompanham a localidade do sistema |
| Tipos de serviço em Android 14 e posteriores | O serviço local declara specialUse para uma sessão iniciada pelo usuário. Políticas de bateria e suspensão podem interromper a execução. Não foi feita validação de distribuição em loja |
| Android 16 e 17 | O resolvedor, a visibilidade e as permissões dependem da interface efetiva e das regras de rede do sistema. Alvos em rede local podem ser restritos. Não há pressuposição de acesso pela versão |

As versões acima são metadados de referência. Os acessos dependem de APIs disponíveis em execução, da permissão e do resultado observado. Não há lista de aparelhos ou condicionais por fabricante, versão do Android, firmware ou versão do servidor.

Fontes [Shizuku API e UserService](https://github.com/RikkaApps/Shizuku-API), [WifiShellCommand no AOSP](https://android.googlesource.com/platform/packages/modules/Wifi/+/refs/heads/android14-release/service/java/com/android/server/wifi/WifiShellCommand.java), [LinkProperties](https://developer.android.com/reference/android/net/LinkProperties), [capabilities](https://developer.android.com/reference/android/net/NetworkCapabilities) e [TelephonyManager](https://developer.android.com/reference/android/telephony/TelephonyManager).
