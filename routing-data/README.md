# Dados do piloto offline

© OpenStreetMap contributors — [Open Database License 1.0](https://opendatacommons.org/licenses/odbl/1-0/).
Consulte [créditos e informações de licença](https://www.openstreetmap.org/copyright).

[`centro-sp-roads.osm.pbf`](./centro-sp-roads.osm.pbf) é a base usada para
gerar o [grafo Valhalla](../app-offline/src/main/assets/centro-sp.tar.gzip).
Ambos são oferecidos sob ODbL 1.0. Coordenadas do extrato (oeste, sul,
leste, norte): `-46.659,-23.567,-46.626,-23.540`.

Em 21/12/2026, nove sub-retângulos (grade 3 × 3) foram baixados da API
de dados `/api/0.6/map?bbox=...`. Com Osmium, os extratos foram agrupados
com `osmium merge` e filtrados com `osmium tags-filter merged.osm.pbf
w/highway r/type=restriction`, incluindo as referências das entidades.
A API retorna entidades que atravessam os limites; o APK limita os
pontos de entrada ao retângulo informado. Os dados incluídos permitem
regenerar o grafo sem acessar a API.
