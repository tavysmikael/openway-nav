# Validação final em hardware e hosts reais

Estas verificações ficam reservadas para a última fase. Builds, CI e emuladores já cobrem o fluxo funcional; não substituem as evidências abaixo. Use pontos públicos de demonstração e anote versão do app, modelo, sistema, resolução e condição da rede. Não anexe coordenadas pessoais a issues ou PRs.

| Alvo | Evidência de conclusão |
|---|---|
| Celular Android e central que aceita APK | Instalar o APK convencional. Negar localização, calcular um trajeto de carro, salvar, fechar o app, ativar modo avião e reabrir. Traçado, manobras, pausa, retomada e chegada funcionam; validar o mapa-base somente dentro do recorte piloto; recálculo indisponível no APK convencional. Testar layout claro/escuro e paisagem na resolução real da central. |
| APK piloto Android 8+ | Em modo avião, abra o mapa-base do Centro de São Paulo, calcule uma rota local e recalcule com um novo par de pontos. Confirme distância, manobras, reabertura da rota salva e rejeição de ponto fora do recorte. Registre ABI, tamanho dos APKs e armazenamento em uso. |
| Desempenho na central | Repetir a mesma rota do README em release ou perfil equivalente. Registrar abertura a frio até o primeiro mapa interativo, fluidez de pan e marcador, latência fria/quente no Valhalla local e PSS durante o percurso. Comparar com a linha de base do emulador sem tratá-la como medição do hardware. |
| iPhone / iPad | Em build de dispositivo, salvar uma rota, fechar o app, ativar modo avião, reabrir e simular. Registrar modelo, iOS/iPadOS e se traçado e instruções continuam visíveis sem mapa-base. |
| Android Auto | Usar telefone com Android Auto completo e [DHU oficial](https://developer.android.com/training/cars/testing/dhu). Verificar descoberta do flavor projetado, renderização do template, próxima manobra, distância e controles de simulação. Depois repetir num host real separado. |
| Android Automotive OS | Instalar o flavor Automotive no host real compatível. Repetir o teste já validado em emulador: abrir, simular, pausar, retomar, chegar e encerrar. Não confundir com o APK convencional. |
| CarPlay | Com autorização e provisionamento de navegação da Apple, registrar a cena do adaptador, conferir a prévia da rota salva primeiro no CarPlay Simulator, depois em veículo. O build iOS atual não ativa o CarPlay. |
| Galileo em receptor móvel | Confirmar medições Galileo reais, registrar observações e efemérides por época e comparar uma solução independente com referência separada em céu aberto e entorno urbano. Testar ausência de Galileo e perda de atualidade. Dados do painel ou do replay não liberam navegação ao vivo. |

Registre separadamente: **build**, **emulador/host de teste**, **dispositivo** e **veículo**. Se uma etapa não foi executada, marque como **não testada**; não transforme a ausência de evidência em aprovação.
