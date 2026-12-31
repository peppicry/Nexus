# Nexus 0.2.1 Beta

## Interface e navegação

- Monitor com medidor de intensidade do sinal, estado da conexão, faixa e padrão de Wi-Fi em níveis diferentes. O cartão expande com um toque. O medidor de intensidade do sinal é independente das medições de latência e das falhas de sondagem.
- O segundo cartão do Monitor destaca protocolo e destino. Relógio e cronômetro distinguem a frequência das sondagens do tempo limite. Toque em qualquer ponto do cabeçalho para editar os ajustes. Jogos e Flutuante ficam lado a lado abaixo da ação principal. Em janelas largas e baixas, os dois primeiros cartões ficam lado a lado para manter o início da sessão ao alcance.
- Com a sessão em andamento, o cartão mostra um cronômetro, botões de pausa e encerramento e uma barra de marcação rápida. O descarte tem ação separada e exige confirmação. Depois de encerrar, use o atalho para o último relatório.
- Os cartões de tráfego separam unidade, valor e tendência e preservam as lacunas dos contadores. A leitura passiva continua opcional.
- Novos tons em claro, escuro e AMOLED. A identidade, o ícone, a tipografia e as escolhas de cores do usuário foram preservados. A navegação flutuante centraliza o título selecionado e adapta os rótulos ao espaço.
- Diagnóstico com uma grade adaptável, destaque para a última medição, acesso aos detalhes e horário em cada teste. O resumo expande quando há problemas. O botão de informações reúne o método e os limites das sondagens.
- Histórico com busca direta, filtros de protocolo, painel de critérios e ordenação, limpeza dos filtros e seleção contextual sem salto para o início da lista. Cada registro mostra o resultado, a rede e a duração. A comparação destaca as sessões A e B.
- Relatório com contagem de tentativas, jitter, taxa de falhas e gráfico antes da tabela expansível. O gráfico adapta a seleção de métricas e períodos à largura disponível. A segunda série usa traço descontínuo. Os valores selecionados ficam em destaque.
- Configurações com indicação do tema e da paleta, controles de ativação distintos dos atalhos, grupos menores em Jogos, alertas e janela flutuante. As ações flutuantes têm área de toque de 48 dp.
- Painéis com fechamento acessível durante a rolagem, adaptação a janelas baixas e fonte ampliada, ícones vetoriais e textos em português, alemão e inglês.

## Atualizações

- Em **Configurações → Verificar atualizações**, uma consulta manual compara a versão instalada à versão estável mais recente de [peppicry/Nexus](https://github.com/peppicry/Nexus/releases). Se houver uma versão mais recente, outro toque abre a página oficial no navegador.
- A consulta respeita as preferências de rede e distingue ausência de publicação pública, versão atual, versão local mais recente, versão desconhecida, limite de consultas e erro de comunicação. Sem login, verificação automática, download silencioso ou exigência de atualização.

## Correções e continuidade

- O analisador Wi-Fi aguarda a primeira consulta para informar se há resultados. A interface diferencia uma falha de leitura de uma lista vazia.
- Ajustes do Monitor exibem o destino configurado. A leitura dos contadores na central de compatibilidade ocorre fora da thread da interface.
- O pacote segue como `app.nexus`, agora com `versionCode 3`. O esquema 2, os registros e as chaves de preferência da 0.2.0 são reutilizados. Nenhuma permissão foi adicionada.
- Consulte o [relatório de validação](docs/VALIDACAO-0.2.1.md) para os cenários testados e limitações.

# Nexus 0.2.0

## Monitor e personalização

- O cartão de rede mostra transporte, validação, sinal em dBm, geração Wi-Fi identificável, banda, IP, DNS privado, custo e portal. Ao expandir, aparecem os parâmetros de rádio, link, telefonia e rotas disponíveis.
- Toque na grade do cabeçalho ou entre em Configurações → Personalizar Monitor. Arraste a alça para mudar a posição. O TalkBack oferece ações de subir e descer. Desmarque um cartão para ocultá-lo. Os controles da sessão ficam sempre acessíveis. O editor também escolhe altura do gráfico, largura dos cartões de tráfego, indicadores de conectividade, favoritos, métrica inicial e cores. Restaurar organização conserva os ajustes de sondagem e os registros.
- Download e upload têm gráficos pequenos, unidades automáticas, tendência e volumes durante a sessão. O toque mostra a origem dos contadores. Com a opção de tráfego passivo ligada, o Monitor consulta os contadores locais mesmo antes de iniciar uma sessão. Sair da tela interrompe essa leitura.
- A escolha do destino continua ao lado dos ajustes. O intervalo e o tempo limite são apresentados separadamente. A ação principal muda ao iniciar e ao pausar. O descarte continua exigindo confirmação.
- As quatro abas, ícone, nome, azul e ciano, opções de tema e cor do usuário permanecem. A linguagem de formas, raios, resposta à pressão e movimento segue as superfícies Expressive do [Spectra](https://github.com/peppicry/Spectra). Protocolo, métrica e estado possuem papéis de cor separados. Ícones e rótulos acompanham as cores.

## Gráficos e eventos

- O gráfico expandido permite escolher latência, variação entre sondagens, falha individual, download, upload, sinal e trecho de rede. Latência e variação podem ser sobrepostas, assim como as duas taxas. Toque para consultar uma amostra, aproxime com dois dedos, navegue horizontalmente ou use os controles de período e seleção.
- Marcadores verticais destacam eventos. Linhas não atravessam mudanças de trecho, pausas ou lacunas. Picos e limites são preservados na redução de pontos para desenho. O estado vazio não contém amostras inventadas.
- Durante uma sessão, use a bandeira para marcar o instante ou escolha um tipo pelo menu ao lado. Depois, abra o relatório para editar a categoria e a nota privada, consultar o estado medido e revisar até 10, 30 ou 60 segundos de cada lado. O vínculo temporal não demonstra causa.

## Diagnóstico e Wi-Fi

- Grade adaptativa com Conexão, DNS, TCP e HTTPS, horário, estado e resultado real mais recente de cada teste na execução do aplicativo. Use o botão de reprodução para executar novamente. Toque no cartão com resultado para examinar as etapas. O diagnóstico completo permite pular a etapa atual ou cancelar o conjunto.
- Metodologia e privacidade ficam disponíveis pelo botão de informação. Abrir a tela não inicia testes.
- O analisador mostra os últimos resultados fornecidos pelo Android, permite filtrar a banda, ordenar o sinal e comparar canais. Os nomes vistos não vão para o histórico. Não há tentativa de associação, mudança de canal ou consulta de credenciais.

## Histórico, comparação e relatórios

- A lista agrupa os dias e mostra resultado, protocolo, hora, duração, destino aplicável, transporte, alterações, resumo de sucessos e minigráfico quando disponível. Há pesquisa, filtros de período, protocolo, rede e resultado e ordenação cronológica ou por duração.
- Pressione e segure ou use Selecionar. É possível selecionar o conjunto filtrado, comparar dois registros, excluir com confirmação ou exportar JSON e CSV. Selecione uma etapa quando o diagnóstico contiver vários protocolos.
- O relatório reúne estatísticas de sessão e trecho, dados iniciais disponíveis, marcadores, alertas, janelas para revisão e metodologia. O botão de repetição reaplica o alvo, protocolo, intervalo e timeout registrados. A política de dados e os limites de execução atuais continuam valendo.
- O compartilhamento explícito usa a folha do Android e um resumo JSON sanitizado. A exportação em arquivo mantém as opções de incluir destino e amostras. As notas permanecem privadas em ambos.

## Jogos, avisos e integração com Android

- Acesse Jogos pelo Monitor ou pelas Configurações. Escolha alvo, protocolo, intervalo e métricas. Para acompanhar durante uma partida em outro aplicativo, habilite a execução em segundo plano e permita notificações antes de iniciar. As métricas pertencem às sondagens do Nexus, ao rádio e aos contadores do aparelho.
- A janela opcional permite ajustar formato, orientação, posição, bloqueio, fonte, escala, opacidade, cores, cantos, métricas e frequência. Arraste o texto. O menu permite recolher, expandir, marcar evento, ocultar ou encerrar a sessão. A permissão especial é solicitada por iniciativa do usuário.
- Alertas configuráveis para latência, jitter, falhas, conectividade, troca de transporte, RSSI Wi-Fi, Shizuku e interrupção da sessão. O usuário escolhe persistência, leituras mínimas, intervalo, silêncio, som, vibração e registro na linha do tempo.
- Widget redimensionável com três níveis de detalhe. O formato ampliado oferece botão de sessão e gráfico quando há dados. No painel rápido, inclua os atalhos de monitoramento e monitor flutuante. Pressionar o atalho de monitoramento inicia ou encerra a sessão. O segundo abre os ajustes quando for preciso configurar o acesso.
- A sessão usa a mesma coleta para todos os consumidores. As 11 operações do Shizuku continuam manuais e somente de leitura. Mudanças na autorização durante a sessão geram eventos sem interromper os testes públicos.

## Persistência e compatibilidade

- O pacote continua sendo `app.nexus`. Versão interna 2. A assinatura de desenvolvimento local é usada para a instalação de teste.
- SQLite mantém a tabela original e os blobs de amostras. Uma tabela de recuperação guarda o último ponto salvo de uma sessão em curso. O resumo dos registros anteriores é preenchido a partir das próprias amostras. A duração conserva a precisão original. A política de retenção configurada e o teto de 100 registros permanecem.
- Preferências antigas continuam na mesma entrada do DataStore. Recursos opcionais ficam desativados por padrão, com exceção da leitura local de contadores na tela visível.
- A interface inclui inglês, português brasileiro e alemão. Consulte o [relatório de validação](docs/VALIDACAO-0.2.0.md) para saber quais operações foram exercitadas em cada ambiente.
