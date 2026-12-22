# OpenWay Nav

Planejamento e simulação de rotas de carro com mapas abertos. A primeira entrega é um APK Android convencional, para celular, tablet e central que aceita APK. Não é um app Android Auto ou Android Automotive OS.

## Arquitetura

| Responsabilidade | Integração | Limite |
|---|---|---|
| Mapa | MapLibre Native; estilos vetoriais Liberty e Dark do [OpenFreeMap](https://openfreemap.org/) | O mapa hospedado requer internet; o mapa-base local cobre o Centro de São Paulo. |
| Rota | Cliente HTTP para o [Valhalla](https://valhalla.github.io/valhalla/api/turn-by-turn/api-reference/), perfil `auto`, instruções pt-BR e geometria polyline6 | Envia dois pontos ao servidor escolhido. O APK não recalcula offline. |
| Posição | Estado local da simulação; interpolação no traçado, por tempo de manobra | Planejamento e simulação não pedem localização. A posição Galileo ao vivo permanece indisponível. |

O motor de simulação é Kotlin puro, separado da rede e do mapa. Simula a 10× e identifica a posição como simulada inclusive na pausa e na chegada. A geometria da rota é desenhada uma vez; os ticks movem apenas o marcador.

A atribuição dos dados do [OpenStreetMap](https://www.openstreetmap.org/copyright) é apresentada pelo controle de atribuição do MapLibre. Não há download em massa dos servidores de tiles do OSM nem registro de coordenadas pessoais. No Android, somente **Iniciar diagnóstico** pede localização precisa para acessar o receptor; o painel não usa a posição recebida. O mapa hospedado recebe as requisições de tiles; o servidor de rotas recebe origem e destino ao tocar em **Calcular rota**. Para não compartilhar esses pontos com o serviço de demonstração, configure seu próprio Valhalla antes de calcular.

## Executar no macOS

Toolchain fixado para esta entrega: JDK 17, Gradle Wrapper 8.13, Android Gradle Plugin 8.11.1, SDK 36, Kotlin 2.2.21, Compose BOM 2025.10.01 e MapLibre Native 11.13.5. A versão mínima Android é API 23; isso não significa que toda central API 23 tenha uma GPU compatível.

Instale JDK 17 e Android Studio (ou SDK CLI, plataforma 36, Build Tools 35.0.0, Platform Tools e emulador). Aponte `JAVA_HOME` e `ANDROID_HOME` para as instalações. Em Mac Apple Silicon, escolha uma imagem de emulador ARM64; em Intel, use x86_64. Para hardware, habilite depuração USB.

```sh
./gradlew :app:lintDebug :app:testDebugUnitTest :app:assembleDebug :app:assembleRelease
adb devices
adb install -r app/build/outputs/apk/debug/app-debug.apk
adb shell am start -n org.openway.nav/.MainActivity
```

O APK de teste é assinado para depuração e permite HTTP para o roteador local. Release exige HTTPS e a configuração de assinatura do distribuidor. A CI publica o APK de teste no check **Android**.

## Roteiro de demonstração

1. Abra o mapa em São Paulo. Não aparece pedido de localização.
2. Marque dois pontos com acesso por carro, por exemplo perto da Praça da Sé e da Avenida Paulista. Para repetir o teste de serviço, use `(-23.5505, -46.6333)` e `(-23.5614, -46.6559)`.
3. Toque em **Calcular rota**. Confira o traçado, o tempo, a distância e as manobras.
4. Toque em **Iniciar simulação**. Observe o progresso e a próxima manobra; pause, retome, aguarde a chegada e encerre. Gire o dispositivo e repita em paisagem.
5. Para testar recuperação, aponte para um Valhalla local, pare o serviço e calcule. Reinicie o serviço e toque em **Tentar novamente** sem remarcar os pontos.

6. Toque em **Salvar rota**, feche o aplicativo e reabra em modo avião. Selecione **Abrir rota salva** e **Iniciar simulação**. O traçado e as manobras são carregados do aparelho sem consultar o Valhalla.

O Android conserva uma rota por instalação, somente após ação explícita, em arquivo privado excluído de backup. Salvar novamente substitui a cópia; **Remover rota salva** apaga a cópia sem apagar a rota que está aberta na sessão. O traçado continua acessível fora da cobertura do mapa-base local; este APK não recalcula offline.

## Valhalla local

Com Docker em execução, forneça um extrato `.osm.pbf` autorizado de São Paulo (por exemplo, recorte obtido com [BBBike](https://extract.bbbike.org/) ou produzido a partir do [extrato Sudeste da Geofabrik](https://download.geofabrik.de/south-america/brazil/sudeste.html)). O script fixa Valhalla 3.6.3. Use um diretório de grafo novo ao trocar de extrato.

```sh
./scripts/start-valhalla.sh /caminho/sao-paulo.osm.pbf
curl -fsS http://127.0.0.1:8002/status
```

No emulador, configure **Servidor Valhalla** como `http://10.0.2.2:8002`. Em aparelho conectado por USB, execute `adb reverse tcp:8002 tcp:8002` e configure `http://127.0.0.1:8002`. O endereço padrão é o [Valhalla público da FOSSGIS](https://valhalla1.openstreetmap.de/), para demonstração sem SLA; não use para testes de carga.

O job de integração converte uma malha sintética pequena para PBF, inicializa o Valhalla e verifica distância, tempo, geometria e manobras. Para reproduzir com Docker, Osmium e jq, use dois terminais:

```sh
mkdir -p routing-data/input
osmium cat tests/fixtures/sao-paulo-synthetic.osm -o routing-data/input/fixture.osm.pbf
OPENWAY_ROUTING_DATA=routing-data/fixture ./scripts/start-valhalla.sh routing-data/input/fixture.osm.pbf
```

```sh
./scripts/check-valhalla.sh
```

## Matriz e próximas validações

| Plataforma | Escopo |
|---|---|
| Android convencional | APK de planejamento e simulação; retrato e paisagem. |
| Central Android com APK | Provisório: ARM64, API ≥ 23, resolução inicial 1024×600 em paisagem, GPU suportada pelo MapLibre. Não certificado em veículo. |
| Web / computador | React, Vite e MapLibre GL JS: planejamento, simulação e uma rota salva por navegador. Não há mapa-base nem recálculo offline. |
| iPhone / iPad | SwiftUI e MapLibre Native 7.1.0, com núcleo Kotlin Multiplatform. Projeto para simulador; sem teste em aparelho real nesta etapa. |
| Android Auto / AAOS | APKs de demonstração separados com templates da Android for Cars App Library. Host AAOS testado no emulador; projeção Android Auto não validada. |
| CarPlay | Adaptador compilado com o app iOS; a cena fica desativada até obter autorização de navegação e provisionamento da Apple. |

Para aceitar Galileo ao vivo, não basta detectar satélites Galileo ou ver que foram usados na última solução do Android. Um motor independente deve gerar a posição somente com observações Galileo identificadas, registrar a proveniência dos insumos e permitir comparação com referência independente. A validação requer dados gravados e medições reais no aparelho. Nenhuma plataforma tem essa validação nesta entrega.

Consulte [o painel GNSS e o replay Galileo em bancada](docs/gnss-validation.md) para reproduzir a avaliação do RTKLIB. A [matriz de integração veicular](docs/vehicle-integration.md) separa base, build, simulador e veículo.

Os testes que exigem aparelho, central ou autorização externa estão reunidos na [validação final](docs/final-validation.md).

## Protocolo de medição

No mesmo aparelho, build e rede, repita a rota pública indicada acima com mapas/roteamento próprios. Registre modelo, ABI, versão do sistema, resolução, versão do dataset e rede. Meça abertura a frio até o mapa aceitar toque (não apenas iniciar a Activity), fluidez durante pan e movimento do marcador, latências do Valhalla com cache frio/quente e memória durante exatamente o mesmo percurso. Use Macrobenchmark e Perfetto no Android; compare Baseline Profiles somente após coletar a linha de base. Resultados do emulador não substituem central real.

## Executar a Web

Use Node.js 24 LTS. As versões de React, TypeScript, Vite e MapLibre GL JS estão fixadas no lockfile.

```sh
cd web
npm ci
npm run lint
npm test
npm run build
npm run preview
```

Abra a URL exibida pelo Vite. No modo de desenvolvimento (`npm run dev`) ou preview, o proxy envia as coordenadas selecionadas ao Valhalla público; defina `OPENWAY_VALHALLA=http://127.0.0.1:8002` antes de iniciar o processo para usar o Valhalla local. Em hospedagem estática, configure um proxy para `/valhalla/route` ou defina `VITE_VALHALLA_ROUTE` como o endereço completo do endpoint HTTPS antes do build. O endpoint externo precisa aceitar CORS. O mapa ainda usa tiles vetoriais do OpenFreeMap.

1. Clique ou toque em dois pontos no mapa. Com teclado, dê foco ao mapa, use as setas para mover e pressione **Enter** para marcar o centro; o botão **Marcar centro do mapa** também funciona.
2. Selecione **Calcular rota**, confira o resumo e as manobras e selecione **Salvar rota**. Salvar novamente substitui a rota anterior neste perfil e origem do navegador; **Remover** apaga a cópia.
3. No build de produção, visite a página online ao menos uma vez em HTTPS ou localhost para instalar o service worker. Desligue a rede, recarregue, escolha **Abrir rota salva** e **Iniciar simulação**. O traçado continua disponível num fundo sem mapa-base. O service worker guarda somente a interface, não os tiles nem as consultas Valhalla. Limpar dados do site remove a rota e o cache da interface.

Os testes de navegador usam Chromium (`npx playwright install chromium && npx playwright test`, após o build). Exercitam seleção por teclado e toque, falha do roteador e retry, rota salva com rede desativada e simulação até a chegada. Android e Web usam o mesmo cenário de progresso em [simulation.properties](tests/fixtures/simulation.properties).

## Executar o iOS

Pré-requisitos: macOS com Xcode 16.4, simulador iOS 18.5, JDK 17 e XcodeGen. Em Apple Silicon:

```sh
./gradlew :shared:linkDebugFrameworkIosSimulatorArm64
xcodegen generate --spec ios/project.yml
xcodebuild test -project ios/OpenWay.xcodeproj -scheme OpenWay \
  -destination 'platform=iOS Simulator,name=iPhone 16,OS=18.5' \
  -derivedDataPath ios/.derived \
  OPENWAY_CORE_DIR="$PWD/shared/build/bin/iosSimulatorArm64/debugFramework" CODE_SIGNING_ALLOWED=NO
```

Abra o projeto gerado no Xcode, selecione o mesmo simulador e use o caminho `OPENWAY_CORE_DIR` acima na configuração de build antes de executar. Para outros alvos, gere o framework correspondente (`linkDebugFrameworkIosX64` ou `linkDebugFrameworkIosArm64`) e use o diretório correspondente. Rodar num iPhone ou iPad requer assinatura Apple; não há distribuição em loja.

O roteiro no iOS é o mesmo em toque: marque origem e destino, calcule, salve, pause/retome a simulação. Em modo avião, abra a rota salva no aparelho para exibir seu traçado sem mapa-base e simular sem recálculo. Os tiles não são baixados para offline. O app não pede localização; as duas coordenadas são enviadas apenas quando o usuário solicita uma rota. O endereço padrão é o Valhalla de demonstração; em uma sessão de desenvolvimento, `OPENWAY_VALHALLA_ROUTE` permite apontar para outro endpoint HTTPS.

Android e iOS usam o núcleo Kotlin Multiplatform para modelos, polyline6, progresso, fases da sessão e rótulo da fonte de posição. SwiftUI e Compose mantêm seus mapas, rede e persistência nas camadas de plataforma.

## Resultados da primeira entrega

Capturas reais do Android 35 ARM64: [planejamento em retrato](docs/android-planning.png) e [simulação pausada em paisagem](docs/android-simulation.png).

- **Unitários (macOS ARM64, JDK 17):** 3 passaram, incluindo decodificação, avanço, pausa, retomada e chegada. Lint, APK de teste e release também passaram localmente.
- **Integração (Docker ARM64, Valhalla 3.6.3):** passou com a malha sintética. A primeira consulta HTTP em processo novo levou **52,9 ms**; cinco repetições, **10,6–17,0 ms** (mediana **11,4 ms**), via loopback. O cache de disco do host não foi limpo. Não representa um grafo urbano grande.
- **Emulador (API 35 ARM64, 1080×2400, SwiftShader):** mapa OpenFreeMap e Valhalla público via rede do host. Dois toques retornaram rota de **2,5 km** no centro de São Paulo. Simulação pausada a 6% conservou o estado ao girar para paisagem, retomou, mostrou chegada a 100% e voltou ao planejamento ao encerrar.
- **Abertura, release assinado localmente:** três partidas a frio do processo até o primeiro mapa completamente renderizado (`reportFullyDrawn`): **2.025 / 1.310 / 1.495 ms** a partir da abertura. O cache persistente não foi apagado; não é uma medida independente da latência do toque.
- **Memória e frames, mesmo release:** um ponto de amostragem durante a simulação teve **188 MiB PSS** e **284 MiB RSS**. Em uma janela curta, `gfxinfo` contou **31 frames**, p50 **17 ms**, p95 **19 ms** e marcou 31 como jank pelo critério atual (zero pelo critério legado). O contador não isola a superfície nativa do mapa e não valida a fluidez do pan nem do marcador. Sem conclusão sobre desempenho real ou ganho de Baseline Profile.
- **Hardware real e integrações veiculares:** não testados. A matriz permanece provisória.

### Mapa-base offline: Centro de São Paulo (Android)

O APK inclui um recorte vetorial de aproximadamente 1,2 MiB, sem busca,
nomes de ruas ou cobertura nacional. Use **Usar mapa offline** ou abra o
app sem conexão. Fora do recorte, o fundo pode ficar vazio; os pontos e
o traçado da rota continuam disponíveis. O recorte usa dados
[© OpenStreetMap contributors](https://www.openstreetmap.org/copyright)
(ODbL), distribuídos como mapa vetorial pela
[Protomaps](https://docs.protomaps.com/basemaps/downloads).
Não há download de tiles públicos do OpenStreetMap.

Para reproduzir, use `go-pmtiles v1.31.2`:

```sh
pmtiles extract https://build.protomaps.com/20261215.pmtiles /tmp/openway-sp.pmtiles \
  --bbox=-46.68,-23.58,-46.60,-23.52 --minzoom=9 --maxzoom=15
pmtiles extract /tmp/openway-sp.pmtiles app/src/main/assets/centro-sp.pmtiles \
  --bbox=-46.659,-23.567,-46.626,-23.540 --minzoom=10 --maxzoom=14
pmtiles verify app/src/main/assets/centro-sp.pmtiles
```

No Android, o arquivo versionado é copiado para armazenamento privado
antes de o MapLibre solicitar os intervalos de bytes. O estilo local
não usa tiles, fontes ou sprites remotos.

### APK piloto com recálculo local (Android 8+)

```sh
./gradlew :app-offline:assembleDebug
adb install -r app-offline/build/outputs/apk/debug/app-offline-debug.apk
```

Abra **OpenWay Nav Offline**, ative o modo avião e marque dois pontos
dentro da cobertura do mapa. Escolha **Calcular offline**. O Valhalla
Mobile roda no próprio processo, sem servidor, e o resultado pode ser
salvo ou simulado. Para recalcular, marque um novo par de pontos.
**Calcular rota**, ao contrário, consulta o servidor configurado.
A edição piloto tem armazenamento separado e não migra rotas do APK padrão.

O grafo piloto cobre somente o recorte demonstrado. As coordenadas
fora do recorte são rejeitadas antes de consultar o motor. Próximo
à borda, a rota pode não existir ou diferir de uma rota calculada no
grafo completo; não use o piloto como cobertura metropolitana.
Não há tráfego ao vivo, posição ao vivo ou mudança na política Galileo.
Web e iOS ainda não incluem mapa-base nem recálculo offline.

O [Valhalla Mobile 0.6.1](https://github.com/Rallista/valhalla-mobile)
requer API 26 e inclui bibliotecas para ARM64, ARMv7, x86 e x86-64.
O APK padrão continua com API mínima 23. O grafo foi construído com
[Valhalla 3.6.3](https://valhalla.github.io/valhalla/building/).
Para regenerá-lo a partir dos dados incluídos, rode
`./scripts/build-offline-graph.sh` com Docker. O PBF incluído contém
vias e restrições (`w/highway`, `r/type=restriction`) e seus membros
referenciados, extraídos da API de dados do OpenStreetMap em 21/12/2026.
O [PBF e o grafo derivado](./routing-data/README.md) são distribuídos sob ODbL.

**Validação do piloto:** emulador Android 15 (API 35, ARM64, macOS),
sem rede ativa. O teste instrumental valida duas rotas distintas com
geometria e manobras e rejeita destino fora da região:

```sh
# Use um emulador de testes isolado; restaure a rede quando terminar.
adb shell cmd connectivity airplane-mode enable
./gradlew :app-offline:connectedDebugAndroidTest
adb shell cmd connectivity airplane-mode disable
```

O teste instrumental é funcional; não mede tempo de rota fria/quente
em release nem substitui um teste em central física.

[Captura do piloto no emulador](docs/android-offline-pilot.png): mapa
renderizado em modo avião, com rota de 2,0 km calculada no aparelho.
