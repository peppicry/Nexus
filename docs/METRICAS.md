# Métricas do Nexus

## Sondagem e identidade

O relógio de duração é `SystemClock.elapsedRealtime()`. Para etapas de alta resolução, o app usa `elapsedRealtimeNanos()` e divide a diferença por 1.000.000. Datas de início usam tempo civil. Uma alteração do relógio civil não entra no cálculo das latências.

Cada sessão congela destino, porta, protocolo, intervalo e timeout. Cada troca de objeto Network, conjunto de transportes ou nome de interface inicia outro trecho, inclusive numa troca Wi-Fi para Wi-Fi identificável pelo Android. A interface e os transportes ficam no histórico local. O identificador de Network só precisa existir em memória. Em uma VPN, o caminho subjacente pode mudar sem informação suficiente para segmentar. Uma troca de ponto de acesso dentro da mesma rede lógica também pode ser invisível.

| Teste | Valor em milissegundos | O que fica fora |
|---|---|---|
| DNS | Desde a chamada ao resolvedor da rede até a entrega das respostas. Pode incluir cache. | Conexão TCP, TLS e HTTP |
| TCP | Apenas `connect` para o primeiro endereço na ordem fornecida pelo Android. | Busca DNS e tráfego de aplicação |
| TLS | Início do handshake até a validação do certificado e nome do host. | Resolução DNS e conexão TCP |
| Primeiro byte | Logo antes de enviar o HEAD até o primeiro byte da resposta. | DNS, TCP e handshake |
| HTTPS total | Antes da resolução até o fim dos cabeçalhos da resposta HEAD. Inclui planejamento local e verificações de rede durante a operação. | Download do corpo, redirecionamentos posteriores e teste de banda |
| Conectividade | Estado das APIs do Android naquele instante. | Qualquer envio ativo |

O DNS usa `DnsResolver.query` na Network selecionada e, se a interface não existir, `Network.getAllByName`. O Android escolhe A e AAAA de acordo com o caminho disponível. A falta de uma família na resposta não prova que o domínio não tenha tais registros no DNS autoritativo. Um IPv4 literal dispensa a consulta DNS e não produz latência de DNS. A porta é compartilhada por TCP e HTTPS. O cliente envia `HEAD /` em HTTP/1.1 com Host e Connection close, valida cadeia e nome do host, não segue redirecionamentos e não envia cookies. Estados de 200 a 399 contam como sucesso. Um 405 pode indicar que o servidor não aceita HEAD. Não há tentativa em outra rede ou em outro endereço após uma falha. O timeout cobre a operação completa, incluindo o DNS.

## Estatísticas por trecho

- **Atual** é a última leitura válida se o último resultado foi sucesso. Uma falha ou pausa limpa o valor atual.
- **Mínimo, máximo e média** usam somente os tempos de sucesso. A média é soma dividida pela quantidade válida.
- **Mediana** usa o elemento central da série ordenada ou a média dos dois centrais.
- **P95** usa a posição `ceil(0,95 × n)`, numerada a partir de 1. A exibição exige 20 sucessos.
- **Jitter** é a média de `|tᵢ − tᵢ₋₁|` nos pares consecutivos válidos da mesma sequência. Exige ao menos um par. Falha, pausa, lacuna e mudança de rede invalidam o par. Uma leitura independente de tráfego não quebra a sequência.
- **Oscilações** contam os pares válidos cuja diferença absoluta chega a 50 ms. É um limiar de visualização, sem inferência sobre a causa.
- **Taxa de falhas** é `100 × (tentativas − sucessos) / tentativas`. Entram DNS, TCP, recusa, falta de rota, timeout, certificado, TLS e HTTP. Cancelamento, troca de rede, indisponibilidade, ausência de rede, portal e bloqueio por preferência de dados não entram no denominador.
- **Êxito das sondagens** é `100 × sucessos / tentativas` a partir de cinco tentativas. Refere-se exclusivamente ao teste, ao destino e ao trecho apresentados. A tela Estatísticas mostra os valores usados. Não há nota geral da conexão nem medição de perda ICMP.
- **Interrupções** registram entradas no estado sem rede, inclusive se a sessão se iniciar sem rede. A perda de validação pelo Android sozinha não comprova queda. A visão ao vivo usa o trecho atual. O histórico permite alternar trechos e ver interrupções da sessão.
- Os gráficos usam o instante monotônico da leitura. A linha se interrompe quando não há leitura válida. Máximos usam marcador de destaque. Linhas verticais sinalizam mudanças de rede. Amplie para escolher 10 s, 30 s, 1, 5 ou 15 minutos ou o período completo. Há consulta por toque e por botões.

## Tráfego e duração

`TrafficStats.getTotalRxBytes/TxBytes` mede o aparelho inteiro, inclusive outros aplicativos e interfaces. Uma VPN pode alterar a contabilização. O trecho indica a rede padrão no período, sem atribuir todos os bytes a ela. Para cada direção, `Mbit/s = Δbytes × 8 / (Δms × 1000)`. O volume é a soma dos deltas válidos. Uma leitura negativa, regressão ou tempo não positivo invalida o delta. A referência reinicia após troca de rede, lacuna importante ou pausa. Não há preenchimento de lacunas com zero. Uma diferença válida igual a zero representa ausência de variação observada.

A frequência de coleta de tráfego e o intervalo entre inícios de sondagens são independentes. Não há sondagens simultâneas na mesma sessão. Um teste lento ou economia de energia pode alongar o intervalo. Não há compensação por rajadas. A duração inclui pausas. Ao retomar depois do limite, a sessão é encerrada. O primeiro limite alcançado entre tempo, tentativas e proteção de 12.000 pontos encerra a coleta. Descartar remove a sessão em curso, encerrar a salva.

## Rádio

O RSSI em dBm e as taxas negociadas vêm do Wi-Fi local. A estimativa do Android vem de NetworkCapabilities em kbit/s e é dividida por 1.000 para exibição. Nenhum desses números mede capacidade fim a fim. O canal é derivado da frequência central, com tratamento dos canais especiais de 2,4 e 6 GHz. A largura indica o anúncio do ponto de acesso em resultado recente identificado, não necessariamente a largura instantânea da transmissão. O sinal móvel usa a primeira leitura válida fornecida pelo sistema quando possível. Em aparelhos com múltiplos SIMs, a correspondência com uma assinatura específica não é garantida.

Referências oficiais [Network](https://developer.android.com/reference/android/net/Network), [DnsResolver](https://developer.android.com/reference/android/net/DnsResolver), [TrafficStats](https://developer.android.com/reference/android/net/TrafficStats), [WifiInfo](https://developer.android.com/reference/android/net/wifi/WifiInfo) e [ScanResult](https://developer.android.com/reference/android/net/wifi/ScanResult).

## Acréscimos da 0.2.0

| Intensidade | Wi-Fi, RSSI | Rede móvel, primeira leitura em dBm |
|---|---|---|
| Excelente | ≥ −55 | ≥ −85 |
| Bom | −67 a −56 | −95 a −86 |
| Regular | −75 a −68 | −105 a −96 |
| Fraco | < −75 | < −105 |

São faixas descritivas do Nexus. A tecnologia, o rádio e o ambiente afetam a interpretação. Elas não classificam a qualidade do serviço. Um sinal forte pode coexistir com atrasos ou falhas. Nenhuma barra é atribuída quando o sistema omite o sinal. O padrão 802.11n corresponde a Wi-Fi 4, ac a 5, ax a 6, ax na banda de 6 GHz a 6E e be a 7. A frequência isolada não determina a geração.

Na análise de canais, cada resultado disponível contribui uma vez no canal primário. Uma rede pode ter vários pontos de acesso. São mostrados somente canais detectados. Para estimar sobreposição, dois intervalos de frequência se intersectam quando a distância entre centros é menor que a soma das meias larguras. Em 80+80 MHz, cada centro é tratado separadamente. A falta de centro ou largura torna a avaliação incompleta. Não são medidos tempo de ocupação, interferência ou carga. As bandas vêm de frequência, padrão e segurança dos campos de [ScanResult](https://developer.android.com/reference/android/net/wifi/ScanResult). Uma marca ESS sozinha não comprova criptografia.

### Traçado e comparação

O eixo X é tempo monotônico desde o início. Latência e jitter usam milissegundos. O jitter da curva é a diferença absoluta do par válido, a estatística agrega os pares. O gráfico de falhas usa 1 para tentativa com falha e 0 para sucesso. O relatório mostra porcentagem. O gráfico de conectividade usa o número do trecho, sem ordenação de qualidade. Sinal é uma fotografia do último valor disponibilizado pelo sistema junto ao ponto coletado. Não se presume uma nova medição de rádio a cada ponto. A latência e os volumes não atravessam trocas de rede. O total da sessão soma os deltas válidos de cada trecho. A tendência compara duas taxas consecutivas da mesma direção. O gráfico ao vivo limita o trabalho de desenho. A visão expandida processa a série inteira e preserva limites, extremos e quebras ao reduzir a quantidade desenhada.

A comparação calcula Δ = B − A e 100 × Δ / A para grandezas com base positiva. Não calcula variação relativa de dBm ou de base zero. Subtração de taxas em porcentagem resulta em pontos percentuais. Comparar um teste isolado com uma sessão inteira não estabelece qual rede é melhor. Uma sondagem individual pode fornecer uma latência, mas não permite calcular jitter ou P95. O diagnóstico local não tem latência de rede.

### Alertas e relatório

- Os limites iniciais são 150 ms de latência, 40 ms de diferença entre pares, 15% de falhas e −75 dBm de Wi-Fi. São ajustáveis. A taxa usada no alerta considera as últimas 10 tentativas do trecho, ou mais se o mínimo configurado for superior. Cada regra exige amostras e tempo persistente antes de disparar. Não há interpolação de um valor de latência entre tentativas.
- A disponibilidade da conexão, o sinal informado e o vínculo Shizuku são verificados pelos estados observados durante a sessão. Recuperação exige perda previamente observada. Uma mudança entre Wi-Fi e rede móvel exige dois transportes inequívocos. Uma condição sustentada gera um aviso. Há um intervalo mínimo por condição mesmo após voltar ao normal. O modo de silêncio usa as horas locais, inclusive na virada do dia. O Android pode bloquear ou reconfigurar os canais.
- O encerramento inesperado só é detectado ao recuperar a sessão na próxima inicialização. Esse aviso é pontual, independente dos limites de persistência. A janela desde o último salvamento pode ser perdida. O rascunho é atualizado periodicamente, ao pausar e ao marcar eventos manuais. O intervalo regular é 15 segundos abaixo de 600 pontos e 60 segundos acima. A recuperação não reinicia sondagens.
- A marcação guarda o instante relativo e civil, o trecho e os últimos indicadores disponíveis. Até 1.000 eventos complementares por sessão. A descrição não altera as medições. Os pontos vizinhos permanecem na série original. A origem das sondagens é o Nexus, inclusive em Jogos.
- Para localizar períodos de interesse, o relatório ordena até três janelas de 30 segundos por proporção de falhas e depois pelo maior tempo observado. Cada janela precisa de pelo menos 3 tentativas no mesmo trecho. Uma janela no topo pode conter apenas resultados bons. O critério serve para navegar e não para atribuir uma causa.
- Uma nota única de estabilidade misturaria protocolos, destinos, intervalos e amostragens que não são equivalentes. Por isso, o relatório apresenta os indicadores individuais e a taxa de êxito com a amostragem mínima documentada.
