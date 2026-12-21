# Integrações veiculares

O APK Android convencional é independente dos clientes veiculares. O núcleo Kotlin fornece rota, manobras, progresso, fase e fonte de posição, mas **não** fornece uma posição Galileo ao vivo. Nenhum adaptador usa a localização genérica como fallback.

| Plataforma | Base preparada | Build | Host / simulador | Veículo |
|---|---|---|---|---|
| Android Auto | `CarAppService`, `NavigationTemplate` e superfície compartilhada no flavor `projected` da [Car App Library 1.7.0](https://developer.android.com/jetpack/androidx/releases/car-app). | APK debug e lint no macOS ARM64. | APK instalado e transporte ADB do DHU 2.0 conectado. O telefone emulado contém somente `AndroidAutoStubPrebuilt`; não houve sessão de projeção validada. | Não testado |
| Android Automotive OS | Flavor `automotive`, pacote launcher e host de templates próprios; não é o APK convencional. | APK debug e lint no macOS ARM64. | App instalado e aberto no AAOS 15 ARM64 (Android 35 ext. 15, 1024×768). O host renderizou os templates e a superfície. | Não testado |
| Apple CarPlay | Delegado iOS, `CPMapTemplate`, janela de mapa e prévia de rota salva. Não registra a cena por padrão. | A CI do PR compila o delegado integrado ao app iOS. | Não testado em host CarPlay; o XCTest do iPhone não conta como teste CarPlay. | Não testado |

## Android Auto e Android Automotive OS

```sh
./gradlew :car:lintProjectedDebug :car:lintAutomotiveDebug \
  :car:assembleProjectedDebug :car:assembleAutomotiveDebug
```

- **AAOS:** use uma imagem Automotive com host de templates. Instale `car/build/outputs/apk/automotive/debug/car-automotive-debug.apk` e abra **OpenWay Nav Demo**. Selecione **Simular trajeto**, pause, retome e encerre. Não tente instalar esse APK dedicado numa central Android convencional.
- **Android Auto:** instale `car/build/outputs/apk/projected/debug/car-projected-debug.apk` num telefone de desenvolvimento com o Android Auto completo. Use o [Desktop Head Unit oficial](https://developer.android.com/training/cars/testing/dhu), com o servidor do host iniciado e a conexão ADB encaminhada, antes de abrir o app na tela projetada.
- O APK de depuração usa o validador de host de desenvolvimento da biblioteca. A configuração release não permite todos os hosts; não houve teste de distribuição ou certificação veicular.

Os dois flavors usam o mesmo traçado de demonstração: 3,814 km nas ruas de São Paulo calculados pelo Valhalla a partir de pontos públicos, na Praça da Sé e na Av. Paulista. O recurso conserva geometria e manobras para abrir sem rede, não contém coordenadas pessoais e carrega atribuição OpenStreetMap. A superfície mostra o **traçado sem mapa-base**, um marcador identificado como simulado e o estado da sessão; isso não é orientação veicular ao vivo nem recálculo offline.

## Apple CarPlay

O app iOS compila `CarPlaySceneDelegate` junto com SwiftUI e MapLibre Native. O delegado conecta uma janela de mapa e um [`CPMapTemplate`](https://developer.apple.com/documentation/carplay/cpmaptemplate); **Rota salva** abre a prévia do trajeto persistido no iPhone. Sem uma posição comprovada, o adaptador não inicia [`CPNavigationSession`](https://developer.apple.com/documentation/carplay/cpnavigationsession).

Para habilitar num alvo provisionado, obtenha a autorização de navegação da Apple para o App ID, configure a capacidade e o entitlement de mapas no perfil de assinatura e registre `CarPlaySceneDelegate` em `UIApplicationSceneManifest` sob `CPTemplateApplicationSceneSessionRoleApplication`, com `CPTemplateApplicationScene` como classe da cena. Essa configuração não vai no app normal sem autorização. Valide primeiro no [CarPlay Simulator](https://developer.apple.com/documentation/carplay/testing-your-app-in-carplay-simulator), depois no sistema real. O build do iPhone no GitHub não dá acesso ao host CarPlay.

[Captura real do AAOS](aaos-simulation.png) após retomar o percurso. No emulador, também foram conferidos a pausa com o marcador e a distância congelados e o retorno à tela inicial ao encerrar.
