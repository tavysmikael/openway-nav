# GNSS: diagnóstico, replay e limite da navegação ao vivo

## Painel Android

No planejamento, abra **Diagnóstico GNSS → Iniciar diagnóstico**. A localização precisa é solicitada nesse momento, não ao abrir o mapa. Android 7.0 (API 24) e um provedor GNSS são requisitos do diagnóstico; continuam opcionais para instalação, planejamento e simulação.

O painel mantém três evidências separadas:

- **Detectados:** satélites reportados no último status Android, agrupados por constelação e deduplicados por SVID.
- **Usados:** satélites que o Android marcou com [`usedInFix`](https://developer.android.com/reference/android/location/GnssStatus#usedInFix(int)) na última solução do sistema. Esse contador **não** informa de qual constelação veio uma posição independente.
- **Brutas:** quantidade de medições no último lote entregue pelo [callback GNSS](https://developer.android.com/reference/android/location/GnssMeasurementsEvent.Callback). Ausência de lote recente não prova que o chipset é incompatível.

Relatórios com mais de cinco segundos não são exibidos como atuais. O painel registra os callbacks apenas em primeiro plano e aciona o provedor GPS para manter o receptor ativo. O listener descarta todos os objetos de posição sem ler as coordenadas. Não há persistência de amostras, coordenadas ou envio de telemetria. Sair do painel encerra a coleta.

## Ensaio de bancada: RTKLIB / Galileo

O [RTKLIB 2.4.3 b34](https://github.com/tomojitakasu/RTKLIB/releases/tag/v2.4.3-b34) foi avaliado em modo ponto simples, frequência E1, máscara de elevação de 15° e máscara de constelação Galileo (8). Não foi incorporado ao APK.

| Entrada | Identificação |
|---|---|
| Observações GNSS reais, gravadas | [WTZR00DEU, Wettzell, 1º de janeiro de 2024](https://igs.bkg.bund.de/root_ftp/IGS/obs/2024/001/WTZR00DEU_R_20240010000_01D_30S_MO.crx.gz), Leica GR50, amostragem de 30 s |
| Efemérides transmitidas | [IGS BRDC00IGS mista, mesmo dia](https://igs.bkg.bund.de/root_ftp/IGS/BRDC/2024/001/BRDC00IGS_R_20240010000_01D_MN.rnx.gz) |
| Referência independente | [IERS/IGN ITRF2020](https://datacenter.iers.org/products/reference-systems/terrestrial/itrf/itrf2020/ITRF2020_GNSS.SSC.txt), DOMES 14201M010, solução 3, publicada antes das observações; posição de 2015.0 propagada com velocidade linear |

A janela de 12:00:00 a 12:59:30 GPST retornou **120/120 posições**, utilizando 4–6 satélites por época. O arquivo de diagnóstico registrou **563 contribuições satelitais**, todas com identificador `E##`, e a soma dos satélites das soluções coincide com esse total. Controle negativo: o mesmo conjunto misto, com as efemérides Galileo retiradas mas sem retirar as demais, produziu **zero posições**. Os identificadores observados foram E02, E07, E08, E19, E27, E30 e E36.

A diferença 3D em ECEF ante a referência foi **RMS 5,13 m**, mínimo 3,68 m e máximo 6,38 m. É uma comparação em escala métrica de um receptor geodésico fixo em uma janela, não calibração de antena, certificação de acurácia nem teste de aparelho móvel. Não foi feita transformação de alta precisão WGS84–ITRF nem correção subdecimétrica pela altura da antena de 0,071 m.

### Reproduzir

Use `rnx2rtkp` 2.4.3 b34 (o ensaio rodou no Debian 12 ARM64, pacote `2.4.3.b34+dfsg-1+b1`) e `CRX2RNX` do [RNXCMP 4.2.0](https://terras.gsi.go.jp/ja/crx2rnx.html). Instale os executáveis pelo fornecedor ou gerenciador da sua plataforma. Baixe os três arquivos oficiais no diretório ignorado `routing-data/gnss-replay`.

```sh
mkdir -p routing-data/gnss-replay
cd routing-data/gnss-replay
curl -fLO https://igs.bkg.bund.de/root_ftp/IGS/obs/2024/001/WTZR00DEU_R_20240010000_01D_30S_MO.crx.gz
curl -fLO https://igs.bkg.bund.de/root_ftp/IGS/BRDC/2024/001/BRDC00IGS_R_20240010000_01D_MN.rnx.gz
curl -fLO https://datacenter.iers.org/products/reference-systems/terrestrial/itrf/itrf2020/ITRF2020_GNSS.SSC.txt
gzip -dk WTZR00DEU_R_20240010000_01D_30S_MO.crx.gz BRDC00IGS_R_20240010000_01D_MN.rnx.gz
CRX2RNX WTZR00DEU_R_20240010000_01D_30S_MO.crx
cd ../..
./scripts/replay-galileo.sh routing-data/gnss-replay
```

O script não usa rede após preparar os arquivos. Ele revisa os registros de satélite, compara a posição com a referência e exige que o controle sem efemérides Galileo não produza posição. Dados e saídas ficam fora do Git.

### O que falta para habilitar ao vivo

Validar num telefone ou central real a cadeia Android de relógio GNSS, observações E1 e efemérides para um motor independente. Conservar, para cada época de validação, a origem do relógio, a lista de observações realmente usadas e indicadores de qualidade e atualidade; reproduzir casos sem dados/sem Galileo e confrontar o resultado com uma referência independente em céu aberto e percurso urbano. A existência de leituras brutas, este ensaio em estação gravada e o teste em emulador não validam o adaptador Android nem liberam a função ao vivo.

### Evidências do APK

- **Mac ARM64 / JDK 17:** quatro testes unitários Android, lint, APK debug e build release passaram. O teste de agrupamento cobre detecção sem uso na solução, o mesmo SVID em constelações distintas e vários sinais do mesmo satélite.
- **Emulador Android 35 ARM64:** painel abriu sem pedir permissão; o diálogo apareceu apenas em **Iniciar diagnóstico**. A negação foi tratada e não bloqueou voltar ao planejamento. Após conceder localização precisa, foram recebidos status e lotes de medições emulados. A [captura](android-gnss.png) mostra seis satélites GPS reportados, nenhum marcado como usado na última solução, e sete medições em um lote. Esses números só validam o caminho de software.
- **Aparelho, central e veículo:** não testados; não se inferiu suporte Galileo do emulador.
- Com as duas permissões revogadas no emulador, o planejamento calculou uma rota real de 5,4 km no Valhalla e iniciou a simulação. O sistema também registrou a remoção dos listeners de GPS e medições brutas ao sair do painel.
