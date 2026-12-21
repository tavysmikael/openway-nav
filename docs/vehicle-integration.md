# Integrações veiculares

O APK convencional permanece separado das extensões de veículo. O núcleo Kotlin já fornece rota, manobras, progresso, fase e fonte de posição; ele não fornece uma solução Galileo ao vivo. Cada extensão deve fazer sua própria adaptação de UI e ciclo de vida, sem consultar a localização genérica como fallback.

| Plataforma | Ponto de integração | Base | Build | Simulador | Veículo |
|---|---|---|---|---|---|
| Android Auto | [Android for Cars App Library](https://developer.android.com/training/cars/apps/navigation): serviço de navegação, `NavigationTemplate` e `NavigationManager`; superfície do mapa mantida no adaptador Android. Validação do host via Desktop Head Unit. | Contratos do núcleo disponíveis; adaptador não implementado | Não | Não | Não |
| Android Automotive OS | Mesmo contrato e templates, mas módulo/pacote Automotive próprio, manifesto e validação próprios numa imagem AAOS. Não confundir com uma central Android que instala APK. | Contratos do núcleo disponíveis; pacote não implementado | Não | Não | Não |
| Apple CarPlay | App iOS hospeda a cena CarPlay; [`CPMapTemplate`](https://developer.apple.com/documentation/carplay/cpmaptemplate) recebe mapa, manobras e estimativas. [`CPNavigationSession`](https://developer.apple.com/documentation/carplay/cpnavigationsession) representa a sessão no host. Requer autorização de navegação da Apple. | App iOS e contratos disponíveis; cena e entitlement não adicionados | Não | Não | Não |

Nenhuma superfície veicular deve anunciar navegação ao vivo sem uma fonte validada. Uma demonstração futura deve manter o rótulo de posição simulada em todos os estados e separar a demonstração da aprovação para uso em veículo.
