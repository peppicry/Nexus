# Privacidade e permissões

## O que sai do aparelho

Ao solicitar sondagens, o usuário escolhe o nome ou IPv4 e a porta. O padrão é `example.com:443`. O resolvedor configurado pelo Android pode receber o nome. O destino enxerga os metadados normais da conexão, como IP de origem, horário, negociação TLS e Host do HTTP. Não há cabeçalhos de identificação do celular, integradores de anúncios, análise de uso, proxy ou captura de conteúdo de outros aplicativos. O app não transmite relatórios automaticamente. Não há ICMP nem teste de saturação do link.

Ao abrir, o app acompanha o estado local. Para contatos externos, o controle de uso de rede vem desligado para celular, rede tarifada, VPN ou classificação incerta. O mesmo cuidado vale para testes manuais. O Nexus não altera a rede padrão e não força tráfego fora da VPN. Uma rota alterada pelo próprio sistema pode deixar bytes já enviados em trânsito. O cancelamento descarta o resultado pendente, cancela o resolvedor quando suportado e fecha a conexão correspondente.

### Atualizações pelo GitHub

O Nexus só verifica versões ao tocar em **Verificar atualizações**. O app envia uma requisição HTTPS a `api.github.com/repos/peppicry/Nexus/releases/latest`, identificada pelo nome Nexus. O GitHub recebe o endereço IP de origem e os metadados normais de uma conexão HTTPS. A comparação ocorre no aparelho. O pedido não inclui a versão instalada, os resultados, o destino configurado, o histórico nem uma credencial. A consulta utiliza a permissão de internet existente e a mesma política de rede das sondagens.

A leitura do JSON é limitada a 512 KiB. O app não segue redirecionamentos da API. O botão de acesso à release usa um endereço fixo do GitHub e só abre outro aplicativo por iniciativa do usuário. O navegador pode usar a própria sessão de login. O Nexus não baixa o APK nem solicita permissão para instalar aplicativos.

## Dados locais

- O DataStore mantém as opções de uso e o destino padrão. Uma mudança no destino não apaga registros antigos.
- O SQLite guarda horário, destino, porta, protocolo, limites relevantes, transporte, interface quando disponível, estatísticas reconstituíveis e resultados resumidos. As amostras são compactadas com gzip. Compactação não é criptografia.
- Prazo inicial de 30 dias, ajustável de 1 a 365 dias, limitado aos 100 registros mais recentes. A expiração é aplicada ao abrir ou recarregar e após gravações. Não há tarefa periódica de manutenção. A soma de amostras por sessão também é limitada.
- Os arquivos privados usam o isolamento do Android. Backup do aplicativo e extração de dados pelo mecanismo de backup do Android foram desabilitados no manifesto e nas regras de transferência. Não há criptografia adicional do banco nem garantia de apagamento físico de páginas SQLite ou de cópias que o usuário já exportou.
- Respostas DNS, endereços de rotas e gateways podem aparecer durante a consulta, mas não são gravados como telemetria, histórico de IP ou texto bruto. Os detalhes do diagnóstico em memória representam aquele teste. Um destino configurado como IP é armazenado localmente como destino. Nenhum SSID, BSSID ou endereço MAC é necessário no histórico.
- O serviço opcional de leitura interpreta linhas em memória. A interface recebe campos selecionados e códigos de retorno. O projeto não registra saídas brutas, exceções de rede com hosts, respostas HTTP ou endereços nos logs da aplicação. Os testes instrumentados usam somente contagens e estados técnicos no relatório. Capturas locais de testes, quando habilitadas, devem ser tratadas como privadas e removidas ao terminar.

## Exportação

JSON e CSV são criados pelo seletor de arquivos do Android. A escolha de um provedor em nuvem pode sincronizar o documento por iniciativa do usuário. Cada arquivo inclui horários, durações, tipo de rede, resultados e métricas por trecho. A exportação padrão não grava IPs, MAC, SSID, BSSID, nome de interface, identificadores de aparelho, credenciais, host ou porta. A preferência de incluir destino expõe o valor configurado, inclusive se for um IPv4. A opção de amostras inclui pontos individuais e tempos relativos. O CSV usa UTF-8 e registros `segment`, `test`, `event` e, quando autorizado, `sample`. Campo ausente significa indisponível. Os horários ainda podem revelar padrões de uso.

## Permissões

| Nome Android | Motivo e efeito da recusa |
|---|---|
| INTERNET | Necessária para DNS, TCP e HTTPS solicitados |
| ACCESS_NETWORK_STATE | Estado, validação, tipo de rede e callbacks |
| ACCESS_WIFI_STATE | Dados do link Wi-Fi que o Android disponibiliza |
| ACCESS_COARSE_LOCATION e ACCESS_FINE_LOCATION | Opcionais, solicitadas em conjunto para o Android oferecer localização precisa. Usadas para identificar a largura do canal da rede atual e mostrar os resultados existentes no analisador Wi-Fi quando solicitado. Nenhuma varredura é iniciada. Sem os dados, a largura do canal pode ficar ausente |
| SYSTEM_ALERT_WINDOW | Acesso especial apenas ao habilitar a janela flutuante. Sem autorização a sessão continua disponível no aplicativo. Não há captura de tela ou serviço de acessibilidade |
| VIBRATE | Vibração opcional pelo canal escolhido para notificações de alerta |
| READ_PHONE_STATE | Opcional para tecnologia móvel. O sistema ainda pode restringir o sinal. O Nexus não consulta IMEI, contatos, histórico de chamadas ou número |
| POST_NOTIFICATIONS | Opcional para avisos e para manter uma notificação visível com a ação Encerrar |
| FOREGROUND_SERVICE e FOREGROUND_SERVICE_SPECIAL_USE | Sessão explícita e limitada iniciada em primeiro plano. Não há início no boot nem wake lock |
| moe.shizuku.manager.permission.API_V23 | Permissão do SDK gerenciada pelo Shizuku. Acesso elevado é opcional e verificado antes das operações |

A consulta a pacotes está limitada ao gerenciador Shizuku. Não são solicitados acesso de uso global, acesso a todos os arquivos, VPN, acessibilidade, gravação de configuração do sistema ou root.

Referências [estado de rede no Android](https://developer.android.com/develop/connectivity/network-ops/reading-network-state) e [tipos de serviço em primeiro plano](https://developer.android.com/develop/background-work/services/fgs/service-types).

## Acréscimos da 0.2.0

A nota do evento é local, limitada a 240 caracteres e excluída dos relatórios. A ação Compartilhar envia somente um resumo JSON ao seletor do Android, omitindo também o destino e as amostras individuais mesmo que estejam ativados para exportação em arquivo. O horário, tipo de evento, transporte, frequência, sinal e valores observados podem revelar hábitos de uso. Os dados privados do Nexus incluem a última gravação de uma sessão em andamento, para recuperação após encerramento inesperado. Encerrar ou descartar conclui a gravação ou apaga esse rascunho.

A janela usa [TYPE_APPLICATION_OVERLAY](https://developer.android.com/reference/android/view/WindowManager.LayoutParams#TYPE_APPLICATION_OVERLAY) e não recebe foco nem toques externos. Outros apps ou o sistema podem ocultá-la. A permissão não libera tráfego móvel, notificações ou execução de fundo. Exibir uma métrica sobre outro aplicativo, em um widget ou em notificações pode torná-la visível a quem estiver olhando a tela.

O analisador usa [resultados já disponíveis no Android](https://developer.android.com/develop/connectivity/wifi/wifi-scan). A tela trabalha com dados temporários e exibe a idade da leitura no momento da consulta. Não requer CHANGE_WIFI_STATE. Os atalhos do [painel rápido](https://developer.android.com/develop/ui/views/quicksettings-tiles) têm vínculo protegido por BIND_QUICK_SETTINGS_TILE. Os comandos de sessão abrem uma atividade privada por PendingIntent imutável. A atividade pública ignora comandos externos. O [widget redimensionável](https://developer.android.com/develop/ui/views/appwidgets/advanced) não agenda coletas próprias.
