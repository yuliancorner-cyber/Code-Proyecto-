# Recurso de excretas porcinas y su potencial energético (biogás → electricidad)

> Notas de investigación compiladas el 2026-12-04. Unidades SI. Donde un dato proviene de un resumen de búsqueda y no se pudo abrir el documento original, se indica "(vía resumen de búsqueda)". Los cálculos propios se marcan como **inferencia** y se muestran con sus supuestos. El capítulo 10 del IPCC 2019 (ipcc-nggip.iges.or.jp) devolvió HTTP 403 y no se pudo leer directamente.

## 1. Producción de excretas por cerdo y categoría (kg/d, L/d, ST, SV) y efecto del manejo del agua

### Takeaway
Un cerdo de engorde (~70 kg de peso medio) excreta ~4,5 kg/d de estiércol tal cual (≈10 % ST), ≈0,45 kg ST/d y ≈0,37 kg SV/d (ASABE D384.2). Una cerda gestante excreta ≈0,45–0,5 kg SV/d. Lo que de verdad cambia de una granja a otra es la cantidad de agua: el purín que llega al digestor va de ~4,5 a ~14 L por cerdo de engorde y día y de ~23 a ~145 L por cerda (según el ciclo y el sistema de lavado). Por eso los diseños por volumen (L/cabeza) no se pueden trasladar de una granja a otra. Los diseños por SV sí.

### Cited Findings
**Valores excretados (base ASABE D384.2, EE. UU.)**
- Lechón de transición (12,5 kg): 87 lb por animal terminado en 36 días (≈1,1 kg/d de estiércol), 90 % de humedad, 10 lb de ST y 8,7 lb de SV por animal (≈0,11 kg ST/d y ≈0,11 kg SV/d). Cerdo de crecimiento-engorde (70 kg, 154 lb): 1.200 lb por animal en 120 días (≈4,5 kg/d), 90 % de humedad, 120 lb de ST (≈0,45 kg/d) y 99 lb de SV (≈0,37 kg/d). Conversión propia a SI a partir de la tabla — [LPELC, tabla 1 "Estimated typical manure characteristics as excreted" (basada en ASABE D384.2)](https://lpelc.org/wp-content/uploads/2019/03/Manure_production_table_1.pdf)
- Estiércol seco (ASABE 2005): 0,13 kg/animal/d para el lechón de 12,5 kg, 0,47 kg/d para el cerdo de engorde de 70 kg y 0,5 kg/d para la cerda gestante de 200 kg. Fracción de SV sobre materia seca: 0,83 en transición y 0,80 en engorde. Los sólidos no incluyen los de la orina — [USDA-ARS, Quantifying GHG Fluxes in Agriculture and Forestry (2014), vía resumen de búsqueda](https://www.ars.usda.gov/ARSUserFiles/60820500/Manuscripts/2014/Man965.pdf)
- Cerda gestante (440 lb ≈ 200 kg): 11 lb/d de estiércol (≈5 kg/d), ST 1,1 lb/d (≈0,5 kg/d), SV 1,0 lb/d (≈0,45 kg/d), 90 % de humedad — [USDA NRCS, Agricultural Waste Management Field Handbook cap. 4 (2008), vía resumen de búsqueda](https://tammi.tamu.edu/files/2014/04/NRCS651ch4.pdf)
- Otras cifras simplificadas por cabeza: 2,3 kg/d de estiércol húmedo y 0,18 m³ de biogás/d ([Engineering ToolBox](https://www.engineeringtoolbox.com/biogas-production-animals-d_1609.html)). En Guinea se miden 2,57 kg/d en razas "modernas" frente a 0,76 kg/d en cerdos locales ([Sci. J. Energy Eng., 2025](https://www.sciencepublishinggroup.com/article/10.11648/j.sjee.20251303.12)).

**Valores IPCC (inventarios de GEI)**
- Tasa de excreción de SV (kg SV por 1.000 kg de masa animal y día) para "market swine" y "breeding swine" por región: Norteamérica 3,3 y 1,8; Europa Occidental 4,5 y 2,4; Europa Oriental 4,0 y 2,0; Latinoamérica 5,0 y 2,7; Asia 5,8 y 3,4; África 7,2 y 4,4; subcontinente indio 7,7 y 4,6; Oriente Medio 4,3 y 2,5; Oceanía 4,0 y 2,1. La página las atribuye a la "Tabla 10.13A", que pertenece al Refinamiento 2019 aunque la página la rotula como IPCC 2006; es una fuente secundaria — [GreenCalculus, AFOLU manure management factors](https://greencalculus.com/data/afolu-manure-management-factors/). **Atención:** 3,3 kg/1.000 kg/d para Norteamérica equivale a ~0,23 kg SV/d para un cerdo de 70 kg, bastante menos que los 0,37 kg/d de ASABE. No se pudo verificar contra el PDF original del IPCC 2019 ([enlace, 403](https://www.ipcc-nggip.iges.or.jp/public/2019rf/pdf/4_Volume4/19R_V4_Ch10_Livestock.pdf)).

**Brasil (Embrapa), por categoría y sistema (incluye agua de lavado)**
- Criterios de diseño de Embrapa Milho e Sorgo (E. A. Konzen, c. 2005–2006) para biodigestores en el Sudeste y Centro-Oeste, con TRH de 22–28 d: cerda en ciclo completo 145 L/cerda/d → 2,22 m³ de biogás → 1,58 m³ CH₄; cerdo de terminación 14 L/cerdo/d → 0,30 m³ de biogás → 0,21 m³ CH₄; cerda en UPL (unidad productora de lechones) 45 L/d → 0,69 m³ de biogás → 0,48 m³ CH₄ — [Konzen, Embrapa, "Aproveitamento energético de biogás: a experiência da suinocultura"](https://www.alice.cnptia.embrapa.br/alice/bitstream/doc/490849/1/Aproveitamentoenergetico.pdf)
- Otra publicación de Embrapa da valores mucho menores: terminación 4,5 L/animal/d, transición 2,3 L/animal/d, 47,1 L por cerda en ciclo completo y 22,8 L por cerda en UPL — [Embrapa, Cartilha de compostagem automatizada, vía resumen de búsqueda](https://www.infoteca.cnptia.embrapa.br/infoteca/bitstream/doc/1079021/1/Cartilha2Edicao1.pdf)
- Embrapa dimensiona los depósitos con "85 litros diários de dejetos na granja por matriz alojada" y 120 d de almacenamiento — [Embrapa, Instrução técnica para o suinocultor](https://www.infoteca.cnptia.embrapa.br/bitstream/doc/443922/1/publicacaoh2k38z7g.pdf)
- En una granja medida se obtuvieron ~38 L por cerda y día, por debajo de la media de la literatura. Embrapa advierte de que estas cantidades "podem sofrer maiores variações, dependendo do sistema de fornecimento de água de bebida e do método de higienização" — [Embrapa, final9091, vía resumen de búsqueda](https://www.alice.cnptia.embrapa.br/alice/bitstream/doc/1115406/1/final9091.pdf)

**Colombia (Guía MinAmbiente, 2021)**
- Supuestos de la guía: cada cerdo genera ~11 L de porcinaza/d (media del hato), 1 UA = 113,7 kg de peso vivo, 1 UA ≈ 19 t de porcinaza/año, porcinaza con ~7 % de materia seca (el ejemplo usa 6 %) y 80 % de SV / 20 % de cenizas. Dilución típica para porcinos 1:4 (1 kg de estiércol por 4 L de agua). Pesos medios por etapa: lactantes 5 kg, precebo 24, levante 35, ceba 45, reemplazo 120, cerdas de cría 250 y machos 240 — [Guía de biogás para el sector porcícola en Colombia, MinAmbiente (2021)](https://economiacircular.minambiente.gov.co/wp-content/uploads/2021/09/guia-biogas-sector-porcicola-ministerio-de-ambiente-desarrollo-sostenible.pdf)
- Tabla de sustratos de la guía (fuente original GIZ/MINENERGÍA Chile 2012): purín porcino con ~7 % ST, SV del 75–86 % de los ST, 20–35 m³ de biogás/t MF, 300–700 m³/t SV y 50–70 % de CH₄. Estiércol porcino sólido: 25 % ST y 55–65 m³/t MF — [misma guía](https://economiacircular.minambiente.gov.co/wp-content/uploads/2021/09/guia-biogas-sector-porcicola-ministerio-de-ambiente-desarrollo-sostenible.pdf)

**Europa**
- Valor estándar alemán (LfL Baviera / KTBL) para el purín porcino: 6,0 % MS, 85 % MOS (materia orgánica seca), 400 NL biogás/kg MOS, 20,4 Nm³/t MF y 60 % CH₄. El valor antiguo de KTBL era 6 % MS, 80 % MOS y 420 NL/kg MOS (≈250 NL CH₄/kg MOS) — [LfL Bayern, Biogasausbeuten (vía resumen de búsqueda)](https://www.lfl.bayern.de/iba/energie/049711/?sel_list=51%2Cl&anker0=substratanker); [KTBL/FNR Kongress 2015](https://www.ktbl.de/fileadmin/user_upload/Artikel/Energie/Biogastagung/11508.pdf)
- Reino Unido: purín porcino 5,5 % MS y 82 % SV. Estiércol sólido porcino ("FYM") 23 % MS y 82,5 % SV — [IEA Bioenergy Task 37 (marzo 2025)](https://www.ieabioenergy.com/wp-content/uploads/2025/09/IEA-Bioenergy-Task-37-Manure-utilization-2025.pdf)

### Inferences
- Los ~11–14 L/cerdo/d de Colombia y Embrapa equivalen a 2,5–3 veces la excreción "pura" de ASABE (~4,5 kg/d). Es decir, el agua de lavado y bebederos diluye el purín hasta ~2–4 % ST. Diluir no cambia el biogás total por cerdo (lo fija la masa de SV), pero sí agranda el digestor, el gasto de calefacción y el coste por m³ de biogás.
- Para dimensionar conviene la cadena **cabezas × kg SV/cab/d × B (m³ CH₄/kg SV)**. Los litros por cabeza solo sirven para el volumen del digestor (V = Q × TRH).
- Granjas de flushing (lavado con agua, típico de lagunas en EE. UU. y Latinoamérica tropical) generan purín de ~1–3 % ST. Las de raspado o fosas bajo slat sin agua añadida dan ~5–10 % ST. La cifra alemana de 6 % MS corresponde al purín de fosa europeo.

### Gaps
- No se pudieron abrir el estándar ASABE D384.2 completo (lactante con camada, verraco, wean-to-finish) ni la tabla clásica de Oliveira (1993, Embrapa) con kg/d y L/d por categoría. Las cifras de cerdas lactantes no están verificadas.
- No se verificaron contra el PDF original los valores por cabeza del IPCC 2006 (Anexo 10A, kg SV/cab/d con masa típica) ni los del Refinamiento 2019.
- No se obtuvieron los valores de KTBL de m³ de purín por plaza de engorde y año.

## 2. Potencial bioquímico de metano (BMP), contenido de CH₄ y rendimientos reales por m³ de purín y por animal

### Takeaway
Los valores de referencia son: Bo ≈ 0,45 m³ CH₄/kg SV (IPCC, países desarrollados) o 0,29 (países en desarrollo); 0,41 m³ CH₄/kg SV (AgSTAR, rendimiento esperado en digestor); 0,32 (Finlandia) y 0,26 (Reino Unido). El biogás lleva 60–70 % de CH₄. Por tonelada de purín (~6 % ST) salen ~20 m³ de biogás (rango 16–36). Por cerdo de engorde y día salen ~0,15 m³ CH₄ ≈ 0,24 m³ de biogás (rango realista 0,1–0,3).

### Cited Findings
- IPCC (Good Practice Guidance 2000 / Directrices 2006): Bo para porcinos de 0,45 m³ CH₄/kg SV en Norteamérica, Europa Occidental, Europa Oriental y Oceanía, y de 0,29 en Latinoamérica, África, Oriente Medio y Asia — [IPCC GPG, CH₄ emissions from animal manure, vía resumen de búsqueda](https://www.ipcc-nggip.iges.or.jp/public/gp/bgp/4_3_CH4_Animal_Manure.pdf). En el Refinamiento 2019 aparecen valores de 0,48 / 0,45 / 0,29 sin región asignada en el fragmento (vía resumen de búsqueda; [IPCC 2019 Ch.10](https://www.ipcc-nggip.iges.or.jp/public/2019rf/pdf/4_Volume4/19R_V4_Ch10_Livestock.pdf), no verificado).
- EPA AgSTAR (2018): asume una producción de metano de 6,6 ft³ CH₄/lb SV añadido (= **0,41 m³ CH₄/kg SV**, conversión propia) para cerdos, frente a 3,84 ft³/lb (0,24 m³/kg) para vacuno de leche. Usa un PCI del metano de 923 Btu/ft³ — [AgSTAR Market Opportunities Report 2018](https://www.epa.gov/sites/default/files/2018-06/documents/epa430r18006agstarmarketreport2018.pdf)
- Finlandia (Miettinen et al., 2022): purín porcino 320 m³ CH₄/t SV; estiércol porcino sólido 230 m³ CH₄/t SV — [IEA Bioenergy Task 37 (2025)](https://www.ieabioenergy.com/wp-content/uploads/2025/09/IEA-Bioenergy-Task-37-Manure-utilization-2025.pdf)
- Reino Unido: purín porcino 260 Nm³/t SV y estiércol sólido 240 Nm³/t SV (son m³ de CH₄: comprobado con el resultado de 205,8 GWh/a para 1,8 Mt) — [IEA Bioenergy Task 37 (2025)](https://www.ieabioenergy.com/wp-content/uploads/2025/09/IEA-Bioenergy-Task-37-Manure-utilization-2025.pdf)
- Alemania: 400 NL biogás/kg MOS con 60 % CH₄ (≈240 L CH₄/kg MOS) y 20,4 Nm³ biogás/t MF ([LfL Bayern, vía resumen de búsqueda](https://www.lfl.bayern.de/iba/energie/049711/?sel_list=51%2Cl&anker0=substratanker)). Otra fuente da 28 Nm³/t con 65 % CH₄ ([heizungsfinder.de](https://www.heizungsfinder.de/bhkw/biogasanlage/substrate/guelle-mist)). El FNR da un rango de 180–360 Nm³/t MOS ([FNR Leitfaden Biogas 2016, vía resumen de búsqueda](https://www.kompost-biogas.info/wp-content/uploads/2024/01/FNR_2016_Leitfaden-Biogas-von-der-Gewinnung-zur-Nutzung.pdf)).
- Colombia: la guía usa 400 L de biogás/kg SV con 60 % de CH₄. Según la guía, "una tonelada de estiércol de cerdo puede generar hasta 60 m³ de biogás", una tonelada de purín 36 m³ y una tonelada de orina solo 25 m³. Por el método de DQO: 0,35 m³ biogás/kg DQO removida, con remoción del 80–90 % sobre una DQO de entrada de 20.000 mg/L — [Guía MinAmbiente Colombia (2021)](https://economiacircular.minambiente.gov.co/wp-content/uploads/2021/09/guia-biogas-sector-porcicola-ministerio-de-ambiente-desarrollo-sostenible.pdf)
- Letonia: 8–22 m³ de biogás por tonelada de purín porcino (media 16) — [LLU, ESRD 2021](https://llufb.llu.lv/conference/economic_science_rural/2021/Latvia_ESRD_55_2021-424-432.pdf)
- Contenido de metano: 50–75 % vol. en biogás genérico ([Guía Colombia](https://economiacircular.minambiente.gov.co/wp-content/uploads/2021/09/guia-biogas-sector-porcicola-ministerio-de-ambiente-desarrollo-sostenible.pdf)). Para el biogás de dejetos porcinos se da ~70 % de CH₄ ([MAPA Brasil, "O potencial da produção de biogás"](https://www.gov.br/agricultura/pt-br/assuntos/sustentabilidade/planoabc-abcmais/projeto-pecuaria-abc/arquivos/04-o-potencial-da-producao-de-biogas.pdf)).
- Rendimientos por animal y día:
  - Terminación: 0,30 m³ biogás / 0,21 m³ CH₄ ([Embrapa/Konzen](https://www.alice.cnptia.embrapa.br/alice/bitstream/doc/490849/1/Aproveitamentoenergetico.pdf)).
  - Cerda en ciclo completo: 2,22 m³ biogás por cerda (incluye su descendencia).
  - Pig genérico: 0,18 m³ ([Engineering ToolBox](https://www.engineeringtoolbox.com/biogas-production-animals-d_1609.html)).
  - Granja de 5.000 cerdos en México: ~390.000 m³ biogás/año ([UAM, Análisis Económico, vía resumen de búsqueda](https://analisiseconomico.azc.uam.mx/index.php/rae/article/download/381/324/915)).
- Un biodigestor experimental de Embrapa Agroenergia (abril 2026) produjo ~3 m³ biogás/d con 5 cerdos (resultado preliminar, sin desglose por categoría) — [FeedFood, vía resumen de búsqueda](https://feedfood.com.br/biodigestor-produz-3-m%C2%B3-de-biogas-por-dia-com-dejetos-de-cinco-suinos-em-teste-da-embrapa/)

### Inferences
- **Valor central por cerdo de engorde (ASABE + AgSTAR):** 0,374 kg SV/d × 0,412 m³ CH₄/kg SV = **0,154 m³ CH₄/d ≈ 0,24 m³ de biogás/d (65 % CH₄)**. Es coherente con el caso de México (0,21 m³/cerdo/d) y con Embrapa (0,30).
- **Ejemplo de la guía colombiana (481 cerdos, ciclo completo, 22 cerdas):**
  - Método por SV: 63.592 m³ de biogás/año = 174 m³/d ≈ 0,36 m³/cerdo/d (≈7,9 m³/d por cerda en ciclo completo).
  - Método por DQO: 47 m³/d ≈ 0,10 m³/cerdo/d.
  - Los dos métodos difieren unas 3,7 veces. Con el purín muy diluido de las granjas tropicales, el método por DQO es más conservador y probablemente más realista.
- **Valor anómalo:** el caso Aliar–La Fazenda (Meta, Colombia) reporta 136.528 m³ de biogás/d con ~72.800 cerdos de ceba, es decir, ~1,9 m³/cerdo/d. Es 6–8 veces cualquier referencia para purín solo. Probablemente sea una errata (¿m³/mes?) o incluya cosustratos. No debe usarse sin verificar.
- **Rango recomendado** para un cerdo de engorde equivalente: 0,10 m³/d (purín muy diluido, laguna tropical sin control, Bo de 0,29) a 0,30 m³/d (digestor bien operado con purín fresco). El valor central es 0,20–0,24 m³/d.

### Gaps
- No se obtuvo una revisión sistemática de BMP de purín porcino medidos en laboratorio. Se cree que el rango típico es 0,25–0,50 m³ CH₄/kg SV, pero no se verificó con una fuente única.
- No se pudo confirmar la tabla de Bo del Refinamiento IPCC 2019 por región y nivel de productividad.

## 3. Reglas prácticas: m³ biogás/cerdo-día, kWh/m³, kWh/cerdo-año, kW por 1.000 cerdos, con ejemplos de 1.000, 5.000 y 20.000 cabezas

### Takeaway
La regla práctica es **1 m³ de biogás (60–65 % CH₄) ≈ 6 kWh de energía primaria ≈ 1,7–2,2 kWh eléctricos** con motor de cogeneración (CHP, 30–40 % de eficiencia eléctrica). Un cerdo de engorde equivalente rinde **~150–170 kWh eléctricos/año** (rango 55–220). Eso supone **~17–22 kW instalados por cada 1.000 plazas de engorde** con factor de capacidad del 90 %: unos 20 kW para 1.000 cerdos, 100 kW para 5.000 y 450 kW para 20.000.

### Cited Findings
- Energía del biogás: 6 kWh/m³ (frente a 10 kWh/m³ del gas natural y del metano) — [Guía MinAmbiente Colombia (2021), tabla de equivalencias](https://economiacircular.minambiente.gov.co/wp-content/uploads/2021/09/guia-biogas-sector-porcicola-ministerio-de-ambiente-desarrollo-sostenible.pdf)
- AgSTAR: un generador típico produce **85 kWh por 1.000 ft³ de CH₄** (= 3,0 kWh/m³ CH₄), con 35 % de eficiencia térmica-eléctrica y 90 % de disponibilidad. Para cerdos, las granjas candidatas son las de **≥2.000 cabezas** con flushing, recarga de fosa o pull-plug (lagunas anaerobias o purín líquido >2.000 animales; fosa profunda >5.000). Además se exige ST <15 % y recogida al menos semanal — [AgSTAR 2018](https://www.epa.gov/sites/default/files/2018-06/documents/epa430r18006agstarmarketreport2018.pdf)
- AgSTAR, Iowa: 13,824 millones de cerdos maduros en 1.997 granjas factibles → 2.070 GWh/año ⇒ **~150 kWh/cabeza/año** (cálculo propio con las cifras del informe) — [AgSTAR 2018, Apéndice B](https://www.epa.gov/sites/default/files/2018-06/documents/epa430r18006agstarmarketreport2018.pdf)
- AgSTAR, total porcino de EE. UU.: 5.409 granjas candidatas, **837 MW** y 6.597.520 MWh/año. El factor de capacidad implícito es 0,90 (cálculo propio) — [AgSTAR 2018, Tabla 1](https://www.epa.gov/sites/default/files/2018-06/documents/epa430r18006agstarmarketreport2018.pdf)
- México (Guanajuato): con una eficiencia global del 30 % se obtienen **1,67 kWh/m³ de biogás**. El estado sumaría ~60 GWh/año ≈ 6,6 MW continuos — [Rev. Mex. Cienc. Agríc. (2015), SciELO](https://www.scielo.org.mx/scielo.php?script=sci_arttext&pid=S2007-07052015000300096)
- Brasil Sur (CIBiogás/ABiogás): 890,8 millones de Nm³ de biogás/año → 1.800 GWh/año, implícitamente **~2,0 kWh/Nm³** — [CIBiogás/UNIDO, Potencial de produção de biogás no Sul do Brasil](https://www.unido.org/sites/default/files/files/2020-04/Potencial%20de%20produ%C3%A7%C3%A3o%20de%20biog%C3%A1s%20no%20Sul%20do%20Brasil.pdf)
- Brasil, MAPA: 4 millones de m³ de biogás/d → ~2 millones de kWh/d (implícitamente solo **0,5 kWh/m³**, muy conservador o inconsistente) — [MAPA/gov.br](https://www.gov.br/agricultura/pt-br/assuntos/sustentabilidade/planoabc-abcmais/projeto-pecuaria-abc/arquivos/04-o-potencial-da-producao-de-biogas.pdf)
- Guinea: "1 m³ de biogás con 50 % de metano equivale en promedio a 4,58 kWh de electricidad". El valor es físicamente alto: 50 % CH₄ ≈ 5 kWh primarios, lo que implicaría una eficiencia de ~92 %. Probablemente confunde energía primaria con eléctrica — [Sci. J. Energy Eng. (2025)](https://www.sciencepublishinggroup.com/article/10.11648/j.sjee.20251303.12)
- Finlandia: granjas típicas con 2.000 m³ de purín de cerdas y 2.500 m³ de purín de engorde generarían 21,8 y 47,7 MWh eléctricos/año con CHP (≈11 y 19 kWh/m³ de purín) — [academia.edu, "Biogas production from pig slurry – feasibility and challenges", vía resumen de búsqueda](https://www.academia.edu/38317677/Biogas_production_from_pig_slurry_feasibility_and_challenges)
- Puebla (México): las granjas con más de 500 cerdos podrían ser autosuficientes en electricidad con biodigestor y motogenerador. En Yucatán, en cambio, las granjas apoyadas por FIRCO "no generan el suficiente CH₄ para poder vender" — [resumen de búsqueda: Redalyc/RMCA](https://www.redalyc.org/pdf/2631/263139243068.pdf); [SciELO, Península v13n2](https://www.scielo.org.mx/pdf/peni/v13n2/1870-5766-peni-13-02-235.pdf)

### Inferences (cálculos propios; supuestos explícitos)
- **Cadena central por cerdo de engorde:**
  - Metano: 0,154 m³ CH₄/d × 3,0 kWh/m³ CH₄ (AgSTAR) = 0,46 kWh/d ≈ **169 kWh/año ≈ 19 W medios**.
  - Con un factor de capacidad del 90 %: **≈21 kW instalados por 1.000 cerdos**.
  - Contraste AgSTAR Iowa: 150 kWh/cab/año ≈ 19 kW/1.000 cabezas.
  - Contraste Embrapa: 0,30 m³ × ~2 kWh/m³ = 219 kWh/año.
- **Escenarios** (biogás por cerdo-día × kWh/m³ de biogás; kW calculados con factor de capacidad del 90 %):

| Escenario | Supuestos | 1.000 cerdos | 5.000 cerdos | 20.000 cerdos |
|---|---|---|---|---|
| Bajo (purín diluido / laguna tropical) | 0,10 m³/d; 1,8 kWh/m³ | 100 m³/d; 66 MWh/a; ~8 kW | 500 m³/d; 328 MWh/a; ~42 kW | 2.000 m³/d; 1.314 MWh/a; ~170 kW |
| Central (ASABE + AgSTAR) | 0,24 m³/d; 2,0 kWh/m³ | 240 m³/d; 175 MWh/a; ~22 kW | 1.200 m³/d; 876 MWh/a; ~110 kW | 4.800 m³/d; 3.504 MWh/a; ~445 kW |
| Alto (digestor bien operado, Embrapa) | 0,30 m³/d; 2,2 kWh/m³ | 300 m³/d; 241 MWh/a; ~31 kW | 1.500 m³/d; 1.205 MWh/a; ~150 kW | 6.000 m³/d; 4.818 MWh/a; ~610 kW |

- **Conversión a "cerdo de engorde equivalente":** una cerda en ciclo completo (con su descendencia) ≈ 7–10 cerdos de engorde en biogás. Embrapa da 2,22 m³/cerda CC frente a 0,30 m³ por cerdo de terminación, ≈7,4. Una cerda en UPL ≈ 2,3 cerdos de engorde (0,69/0,30).
- **Umbrales de escala:**
  - Con 1.000 cerdos (~20 kW) la electricidad apenas cubre el autoconsumo de la granja. Esto coincide con la evidencia de FIRCO en Yucatán.
  - El umbral de rentabilidad de AgSTAR (≥2.000 cabezas) corresponde a ~40 kW.
  - Por encima de ~5.000 cabezas (~100 kW) se alcanza el tamaño de motor-generador comercial estándar.

### Gaps
- No se obtuvo una tabla oficial de AgSTAR o KTBL en "kW por 1.000 cerdos" ni la herramienta de cribado de granjas de AgSTAR (FarmWare / AD screening tool). Las cifras de kW/1.000 cabezas son derivadas.
- No se verificó la eficiencia eléctrica de motores pequeños (<100 kW) frente a grandes (>500 kW). Se cree que va de ~30 % a ~42 %, pero no hay fuente en estas notas.

## 4. Codigestión: aumento de rendimiento y mezclas típicas

### Takeaway
El purín porcino solo tiene poca energía por tonelada (~20 m³ de biogás/t) y una relación C/N baja (~6). Por eso la mayoría de las plantas eléctricas o de biometano de escala comercial lo co-digieren. Pequeñas dosis de glicerina cruda (≈1–6 % p/p) o de residuos de matadero o alimentarios pueden aumentar el metano entre un 19 % y más de un 150 %. En Dinamarca el estiércol aporta ~3/4 de la masa de entrada pero solo ~1/3 del gas. Las mezclas purín + ensilado de maíz no muestran sinergia y a veces son ligeramente antagónicas.

### Cited Findings
- Dinamarca: "While livestock manure accounts for about three-quarters of feedstock for the biogas plants in tonnes, it only delivers about one-third of the gas". El escenario "Green Policy" proyecta que el estiércol sea el 79 % de la entrada en 2035 — [Biogas Danmark, Biogas Outlook 2024](https://www.biogas.dk/wp-content/uploads/2024/05/Biogas-Outlook-2024-05-30-WEB-engelsk.pdf)
- Glicerina:
  - Un suplemento del 6 % de glicerina elevó el metano de 569 a 679 NL CH₄/kg SV (+19 %) en mezclas con ensilado de maíz — [Amon et al., "Optimising methane yield… glycerine supplementation" (ResearchGate)](https://www.researchgate.net/publication/222524473_Optimising_methane_yield_from_anaerobic_digestion_of_manure_Effects_of_dairy_systems_and_of_glycerine_supplementation)
  - En Brasil, 5 % p/p de glicerol cruda en purín porcino aumentó significativamente el biogás, mientras que 20, 30 y 40 % p/p resultaron inhibitorios — [African J. Agric. Res., estudio brasileño](https://academicjournals.org/journal/AJAR/article-abstract/754874C57439)
  - En la literatura se reportan aumentos de metano de +14 % a +226 % con glicerol cruda. Un estudio de purín porcino + glicerina da +125 % de metano y +222 % de biogás frente al purín solo. Otro observó mejoras hasta un 8 % de glicerina, pero el sistema falló después por H₂S y espuma. La atribución exacta de cada cifra a su artículo no se pudo verificar — [resumen de búsqueda: Springer WASP 2016](https://link.springer.com/article/10.1007/s11270-016-2773-7); [Astals et al., Co-digestion of pig manure and glycerine](https://www.researchgate.net/publication/49706989_Co-digestion_of_pig_manure_and_glycerine_Experimental_and_modelling_study)
- Purín porcino + residuo de matadero pasteurizado + glicerina: subir la relación C/N poco a poco de 6 (purín solo) a 8–10 (mezclas ternarias) mejoró el rendimiento y la velocidad de producción de metano sin fallo del proceso. Se reporta +153 % de metano con C/N de 10,3 frente al purín solo — [Waste Management 2017, ScienceDirect](https://www.sciencedirect.com/science/article/abs/pii/S0956053X16307590)
- Índice de sinergia (rendimiento real / esperado) para estiércol porcino + residuo de matadero 1:1: 1,10, frente a 1,18 con estiércol vacuno. El beneficio depende de la proporción de residuo de matadero fácilmente degradable — [Energies 2024, 17(12):3027](https://doi.org/10.3390/en17123027)
- Meta-análisis de codigestión de estiércoles: las mezclas purín + ensilado fueron "always antagonistic", con 5,7–7,6 % menos rendimiento que lo predicho por monodigestión (relación 0,5:0,5 en SV). Otro estudio multisustrato reporta +30 % al añadir purín porcino a ensilado de maíz — [Meta-analysis, ResearchGate](https://www.researchgate.net/publication/344992163_Methane_yields_during_anaerobic_co-digestion_of_animal_manure_with_other_feedstocks_A_meta-analysis); [Multi-feedstock AD](https://www.researchgate.net/publication/374751530_MULTI-FEEDSTOCK_ANAEROBIC_DIGESTION_TO_ENHANCE_2_ND_GENERATION_METHANE_PRODUCTION)
- Paja de arroz + estiércol porcino (China) se estudia con pretratamiento celulolítico — [Frontiers/PMC7889596](https://www.ncbi.nlm.nih.gov/pmc/articles/PMC7889596/). Una planta china descrita por IEA procesa 463 t/d de residuos agrícolas, entre ellos 333 t de estiércol de pato y 120 t de estiércol porcino, más residuos de cultivo — [IEA Bioenergy Task 37 (2025)](https://www.ieabioenergy.com/wp-content/uploads/2025/09/IEA-Bioenergy-Task-37-Manure-utilization-2025.pdf)
- Ejemplos de mezclas en España:
  - Proyecto en Galicia: 1,24 Mt/año de purín excedentario → ~300 GWh de biometano ([Campo Galego](https://www.campogalego.es/la-xunta-anuncia-una-gran-planta-de-biogas-partir-de-purines-ganaderos/)).
  - Proyecto de La Sentiu de Sió (Cataluña): 227 GWh/año, con el purín porcino como ~26 % de la mezcla, más estiércoles, lodos y residuos agroalimentarios (vía resumen de búsqueda; [Segre](https://www.segre.com/es/comarcas/250107/los-proyectos-de-biogas-ya-cubren-la-produccion-de-purin_683811.html)).
- En Canadá algunas plantas de vacuno lechero aceptan purín porcino o gallinaza de granjas cercanas para aumentar el rendimiento. Otras lo evitan por riesgos sanitarios — [IEA Bioenergy Task 37 (2025)](https://www.ieabioenergy.com/wp-content/uploads/2025/09/IEA-Bioenergy-Task-37-Manure-utilization-2025.pdf)

### Inferences
- El caso de Galicia implica ~242 kWh/t de purín (≈24 m³ CH₄/t). Es el doble del valor KTBL para purín solo (~12 m³ CH₄/t), lo que sugiere cosustratos o purín más concentrado.
- Regla práctica: los cosustratos ricos en carbono y lípidos (glicerina, grasas, residuos alimentarios y de matadero) en un 5–20 % de la masa pueden duplicar o triplicar el biogás por m³ de digestor. Al mismo tiempo diluyen el amoníaco y corrigen la C/N de ~6 a ~10–20. Glicerina por encima de ~5–8 % arriesga acidificación, espuma y H₂S.
- En Latinoamérica los cosustratos más disponibles son la glicerina de biodiésel (Brasil, Argentina, Colombia), los residuos de matadero y frigorífico, la vinaza y la torta de filtro (Brasil), y los residuos de palma y de café (Colombia). No hay estudios cuantitativos de estas mezclas con purín en estas notas.

### Gaps
- No se encontró una revisión única que dé un "factor multiplicador" estándar por cosustrato para purín porcino.
- No se obtuvieron mezclas típicas por país (p. ej., la práctica alemana de purín + ensilado de maíz bajo la EEG, la exigencia de ≥80 % de estiércol en plantas pequeñas, ni la práctica danesa de purín + paja + residuos industriales en porcentajes concretos).

## 5. Potencial técnico nacional y global; cuánto se aprovecha

### Takeaway
FAOSTAT da **~962 millones de cerdos en el mundo (2024)**, no los ~770–800 M que se suelen citar con datos de USDA para países seleccionados. Aplicando la tasa central por cabeza (0,154 m³ CH₄/d), el potencial teórico global del estiércol porcino es de ~54 mil millones de m³ CH₄/año ≈ 540 TWh primarios ≈ **160 TWh eléctricos/año (~18 GW medios)**. El potencial técnico real es probablemente una fracción menor, por la producción de traspatio, la dilución y las pérdidas. Hoy se aprovecha muy poco: ~1 % del estiércol de granjas grandes en China, ~8 % del universo porcícola en México y algunos cientos de digestores en EE. UU. La gran excepción es Dinamarca (27 % del purín porcino y 35–40 % de todo el estiércol digerido).

### Cited Findings
**Censos (FAOSTAT vía Our World in Data, existencias 2024)**
- Mundo 962,4 M (2022: 984,9 M; 2023: 965,7 M); China 427,4 M; UE-27 132,1 M; EE. UU. 74,9 M; Brasil 43,9 M; España 34,6 M; Vietnam 26,5 M; Alemania 21,3 M; México 19,9 M; Dinamarca 11,6 M; Colombia 10,7 M; Argentina 6,1 M; Perú 3,5 M; Chile 2,8 M; Ecuador 0,9 M — [FAO (2025) vía Our World in Data, CSV](https://ourworldindata.org/grapher/pig-livestock-count-heads)
- Datos más recientes: EE. UU. tenía 75,5 M cerdos el 1-dic-2025 ([USDA NASS Hogs and Pigs, dic. 2025](https://esmis.nal.usda.gov/sites/default/release-files/795702/hgpg1225.txt)). La UE tenía 131,5 M a finales de 2025, un −0,5 % interanual ([AHDB/Eurostat](https://ahdb.org.uk/news/eu-pig-herd-contraction-eases-as-breeding-numbers-steady-eu-pork-update)).

**Global**
- Todo el estiércol (bovino, búfalo, porcino y pollos) podría generar **2.600–3.800 TWh** si se digiriera todo. No se desglosa la parte porcina — [World Biogas Association, Global Potential of Biogas (2019)](https://www.worldbiogasassociation.org/wp-content/uploads/2019/07/WBA-globalreport-56ppa4_digital.pdf)

**China**
- En 2016 se generaron ~3.800 Mt de estiércol, de ellas **1.800 Mt porcinas**, con <60 % de utilización integral. En 2021 la cifra bajó a 3.050 Mt (−19,7 % frente a 2015).
- Se faenaron 700 M de cerdos de engorde en 2022. La cuota de cerdos en granjas grandes (>500 cabezas/año) pasó del 2,5 % en 1998 al 37,52 % en 2020.
- Solo **~1 %** del estiércol de granjas grandes va primero a biogás y >75 % del estiércol porcino y vacuno se almacena para uso agrícola.
- Proyección del China Biogas Industry Development Report: biogás de estiércoles de 169 bcm (2030) y 371 bcm (2060).
- Fuente de todo lo anterior: [IEA Bioenergy Task 37 (marzo 2025)](https://www.ieabioenergy.com/wp-content/uploads/2025/09/IEA-Bioenergy-Task-37-Manure-utilization-2025.pdf)
- Estudio con datos de 1998: los cerdos aportan 5,7 TWh eléctricos de 60,1 TWh de todos los animales, con eficiencia de recogida de 0,9 — [Li Jingjing, Energy for Sustainable Development](https://acee.princeton.edu/wp-content/uploads/2016/10/Li_01_ESD_China_biomass_energy.pdf)
- Estudio por condado (todas las especies): 54,87 bcm de biogás ≈ "356,04 TWh de electricidad" — [SSRN 5097112](https://papers.ssrn.com/sol3/papers.cfm?abstract_id=5097112). **Inconsistente:** 54,87 bcm × ~6 kWh/m³ ≈ 329 TWh *primarios*, así que 356 TWh no pueden ser eléctricos.

**EE. UU.**
- AgSTAR (2018, censo agrícola 2012) identifica **5.409 granjas porcinas candidatas**, con 837 MW, 6,6 TWh/año y 77 mil millones de ft³ CH₄/año (~2,2 bcm).
- Estados principales: Iowa 2.070 GWh, Carolina del Norte 1.040, Minnesota 651, Illinois 464 e Indiana 350.
- En agosto de 2017 operaban ~250 digestores en todo el sector ganadero.
- Fuente: [AgSTAR 2018](https://www.epa.gov/sites/default/files/2018-06/documents/epa430r18006agstarmarketreport2018.pdf). Página actual: "over 8,000 large dairy and hog operations… nearly 16 million MWh… 2,010 MW" ([AgSTAR Data and Trends](https://www.epa.gov/agstar/agstar-data-and-trends)).

**UE y países europeos**
- Dinamarca:
  - En 2023 se digirió ~35 % de todo el estiércol (12,678 Mt) ([RGO, "Hidden but Harmful"](https://rgo.dk/wp-content/uploads/Hidden-but-Harmful-Tackling-Methane-Emissions-in-Biogas-Production.pdf)). En 2024 la cifra fue ~40 % ([Agriculture & Food](https://agricultureandfood.co.uk/news-and-statistics/news/denmark-accelerates-biogas-production/)).
  - Purín porcino: ~17,4 Mt/año, de las que ~4,7 Mt (**27 %**) se digieren. El sector se ha fijado como meta ~60 % en 2030 (sin fecha clara del 27 %; misma fuente).
  - Escenarios para 2030: 54 % ("Frozen Policy") o 73 % ("Green Policy") del estiércol digerido ([Biogas Outlook 2024](https://www.biogas.dk/wp-content/uploads/2024/05/Biogas-Outlook-2024-05-30-WEB-engelsk.pdf)).
- Finlandia: potencial del estiércol porcino de 0,495 TWh/año de energía (biogás), de un total de 3,645 TWh de todo el estiércol (Miettinen et al., 2022). La tabla dice "1 m³ CH₄ = 1 kWh", probable errata por ~10 kWh — [IEA Task 37 (2025)](https://www.ieabioenergy.com/wp-content/uploads/2025/09/IEA-Bioenergy-Task-37-Manure-utilization-2025.pdf)
- Reino Unido: purín porcino 1,8 Mt → 205,8 GWh/año; estiércol sólido porcino 2,2 Mt → 956,6 GWh/año (energía del metano) — [IEA Task 37 (2025)](https://www.ieabioenergy.com/wp-content/uploads/2025/09/IEA-Bioenergy-Task-37-Manure-utilization-2025.pdf)
- España:
  - Producción de purín estimada en ~50–60 Mt/año según la fuente (vía resumen de búsqueda: [Retema](https://www.retema.es/actualidad/biogas-la-gran-oportunidad-para-los-purines), [El Español 2025](https://www.elespanol.com/invertia/opinion/20250218/purines-problema-recurrente/923777620_12.html), [Agencia Andaluza de la Energía](https://www.agenciaandaluzadelaenergia.es/sites/default/files/Documentos/estudio_basico_del_biogas_0.pdf)). De ellas, ~7 Mt serían excedentarias.
  - Hoja de Ruta del Biogás (MITECO, 2022): meta mínima de 10,41 TWh de biogás en 2030. En 2020 había 146 instalaciones, que producían ~2,74 TWh. El potencial total (todos los sustratos) es de 20,11–34,46 TWh/año, y los purines porcinos están entre los recursos de mayor disponibilidad — [Hoja de Ruta del Biogás](https://www.aecim.org/wp-content/uploads/2022/03/hoja-ruta-biogas.pdf); [Cámara de Comercio (2021)](https://www.camara.es/sites/default/files/publicaciones/informe_camara_comercio_espana_-_hoja_ruta_biogas_-_septiembre_2021.pdf)
  - El plan de biodigestión de purines de 2008 preveía tratar 9,47 Mt/año entre 2008 y 2012 — [MAPA, Plan de biodigestión de purines](https://www.mapa.gob.es/es/ganaderia/temas/requisitos-y-condicionantes-de-la-produccion-ganadera/PLAN_BIODIGESTION_PURINES_63_tcm30-105266.pdf)

**Brasil**
- Sur de Brasil: 890,8 M Nm³ de biogás/año de la suinocultura → 1.800 GWh/año eléctricos — [CIBiogás/ABiogás (2020/2022)](https://www.unido.org/sites/default/files/files/2020-04/Potencial%20de%20produ%C3%A7%C3%A3o%20de%20biog%C3%A1s%20no%20Sul%20do%20Brasil.pdf); [ABiogás 2022](https://abiogas.org.br/wp-content/uploads/protectedfiles/Potencial%20de%20Produ%C3%A7%C3%A3o%20de%20Biog%C3%A1s%20Mapeamento%20de%20Substratos%20e%20sua%20Convers%C3%A3o%20Energ%C3%A9tica%20no%20Sul%20do%20Brasil%20(2022).pdf)
- Nacional (MAPA, sin fecha clara): 4 M m³ de biogás/d → ~2 M kWh/d (60 GWh/mes, ~350.000 hogares) — [MAPA/gov.br](https://www.gov.br/agricultura/pt-br/assuntos/sustentabilidade/planoabc-abcmais/projeto-pecuaria-abc/arquivos/04-o-potencial-da-producao-de-biogas.pdf)
- ABiogás (2020, datos de 2019): potencial nacional de todos los sectores de 84,6 mil millones de Nm³/año de biogás — [Revista MADE/UFPR 2024](https://revistas.ufpr.br/made/article/download/88929/52191/389677)
- Cifra de ~2,7 mil millones de m³/año atribuida a la ABiogás para dejetos porcinos. No está claro si es biogás o biometano — [Gobierno de SP](https://agricultura.sp.gov.br/arquivos/917); [Engie](https://www.alemdaenergia.engie.com.br/producao-de-biogas-com-rejeitos-de-porcos-avanca-no-brasil/)
- Oeste de Paraná: 110,7 M m³ de biogás → 158 GWh/año por un método, frente a 49,0 M m³ → 70 GWh/año por el método IPCC — [Embrapa BiogásFert](https://www.embrapa.br/documents/1355242/0/Biog%C3%A1sFert+-+Potencial+te%C3%B3rico+de+produ%C3%A7%C3%A3o+de+biog%C3%A1s+e+energia+el%C3%A9trica+a+partir+da+biomassa+residual+da+suinocultura+da+regi%C3%A3o+oeste+do+Paran%C3%A1.pdf)

**México**
- Solo ~8 % del universo porcícola tiene proyectos de biodigestión, lo que deja >90 % de potencial — [UNAM/Ecotec, Diagnóstico nacional de sistemas de biodigestión](https://ecotec.unam.mx/wp-content/uploads/Diagnostico-Nacional-de-los-Sistemas-de-Biodigestion.pdf)
- Guanajuato: ~60 GWh/año ≈ 6,6 MW ([SciELO 2015](https://www.scielo.org.mx/scielo.php?script=sci_arttext&pid=S2007-07052015000300096)). Chiapas: 5,38 M m³ de biogás/año en 39 granjas tecnificadas de >400 cerdos en 14 municipios ([Redalyc RMCA](https://www.redalyc.org/pdf/2631/263139243068.pdf)).

**Colombia**
- Inventario tecnificado ~6,5 M cerdos (ICA 2018). Potencial factible ~1.500.000 GJ/año (1,5 PJ). La capacidad instalada de biomasa de todo tipo es de 40 MW (UPME 2016).
- Anexo por departamentos (UNAL & TECSOL 2018): Antioquia 58,95 M m³ de biogás/año (35,37 M m³ CH₄); Cundinamarca + Boyacá 18,25 M; Valle + Cauca 17,99 M; el resto de regiones entre 1,2 y 10,8 M m³.
- En 2007 había un estimado no oficial de 5.500–5.700 biodigestores, la mayoría con fallas.
- Fuente: [Guía MinAmbiente (2021)](https://economiacircular.minambiente.gov.co/wp-content/uploads/2021/09/guia-biogas-sector-porcicola-ministerio-de-ambiente-desarrollo-sostenible.pdf)

**Vietnam**
- Evaluación GMI (~2009–2010): ~27 M cerdos, ~15 % en granjas comerciales — [GMI Vietnam summary](https://www.globalmethane.org/documents/ag_vietnam_res_assessment_summary.pdf)
- Más de 250.000 digestores construidos (sin fecha clara) — [The ASEAN Post](https://theaseanpost.com/article/pig-waste-powers-vietnam)
- Banco Mundial: usando el 15 % del estiércol porcino y el 5 % del bovino se obtendrían ~156 M m³ de biogás/año. La ganadería está dominada por pequeños hogares, lo que limita las plantas grandes con generación eléctrica — [World Bank, Biomass Atlas for Vietnam](https://documents1.worldbank.org/curated/en/428301536212059608/pdf/Final-Report-on-Biomass-Atlas-for-Vietnam.pdf)

### Inferences
**Potencial teórico "de techo"** (cálculo propio): existencias FAOSTAT 2024 × 0,154 m³ CH₄/cabeza/d × 365 × 3,0 kWh_e/m³ CH₄. Supone que todo el hato produce como un cerdo de engorde de ASABE y que se recoge el 100 %. Es un **límite superior**: el potencial técnico realista probablemente sea un 30–60 % de estas cifras.

| País o zona | Existencias 2024 (M) | bcm CH₄/año | TWh primarios | TWh_e/año | MW medios |
|---|---|---|---|---|---|
| Mundo | 962 | 54,1 | 539 | 162 | ~18.500 |
| China | 427 | 24,0 | 240 | 72 | ~8.200 |
| UE-27 | 132 | 7,4 | 74 | 22 | ~2.500 |
| EE. UU. | 75 | 4,2 | 42 | 12,6 | ~1.440 |
| Brasil | 44 | 2,5 | 25 | 7,4 | ~850 |
| España | 34,6 | 1,9 | 19 | 5,8 | ~665 |
| Vietnam | 26,5 | 1,5 | 15 | 4,5 | ~510 |
| Alemania | 21,3 | 1,2 | 12 | 3,6 | ~410 |
| México | 19,9 | 1,1 | 11 | 3,3 | ~380 |
| Dinamarca | 11,6 | 0,65 | 6,5 | 2,0 | ~220 |
| Colombia | 10,7 | 0,6 | 6,0 | 1,8 | ~205 |
| Argentina | 6,1 | 0,34 | 3,4 | 1,0 | ~120 |
| Perú | 3,5 | 0,2 | 2,0 | 0,6 | ~70 |
| Chile | 2,8 | 0,16 | 1,6 | 0,5 | ~55 |

**Contrastes**
- EE. UU.: el techo teórico es de 12,6 TWh_e, frente a 6,6 TWh_e en granjas factibles según AgSTAR (~52 %). Es razonable, porque las granjas grandes concentran la mayor parte del hato.
- España: con 55 Mt de purín × 12 m³ CH₄/t (KTBL) salen ~6,6 TWh primarios ≈ 2 TWh_e, frente a 5,8 TWh_e por cabezas. El purín español real está más diluido o ha sufrido pérdidas que el valor ASABE.
- Colombia: la suma del Anexo 1 da ~140 M m³ de biogás y ~84 M m³ CH₄/año ≈ 290 GWh_e al 35 %. Los 1,5 PJ "factibles" equivalen a ~146 GWh_e (~17 MW medios).
- Brasil: el potencial del Sur (1,8 TWh_e) está entre 2 y 3 veces por encima del total nacional del MAPA (~0,73 TWh_e/año). Esto refleja supuestos muy distintos: el MAPA usa solo ~0,5 kWh/m³.

**Grado de aprovechamiento**
- Es bajísimo en China (~1 % del estiércol de granjas grandes), México (~8 % de las granjas) y Colombia (40 MW de biomasa total, no solo porcina).
- Es intermedio en EE. UU.: ~250 digestores en todo el sector ganadero en 2017, frente a 8.100 candidatos.
- Es alto en Dinamarca (27 % del purín porcino; 35–40 % de todo el estiércol).

**Número global de cerdos:** las cifras de ~770–800 M probablemente proceden de USDA FAS (selección de países, existencias a inicio de año). Para un informe global conviene citar FAOSTAT (~962 M en 2024) y explicar la diferencia.

### Gaps
- No se encontró una estimación global publicada **solo para porcinos** en TWh. Las cifras globales de estas notas son inferencias propias.
- Sin datos verificados para Alemania (el artículo MDPI de 2016 "Unlocking the Energy Potential of Manure" dio 403), ni para Chile o Argentina (no se encontraron estimaciones nacionales específicas), ni para Perú.
- No se obtuvo la cifra actual (2024–2026) de digestores porcinos en operación en EE. UU. (base de datos AgSTAR), Brasil (CIBiogás BiogasMap) o España.
- La cifra nacional de ABiogás para suinocultura (~2,7 bn m³) no está verificada en su unidad (biogás o biometano) ni en su año.

## 6. Factores que reducen el rendimiento real

### Takeaway
Las mayores pérdidas reales vienen de cuatro factores:
- El **almacenamiento previo** del purín, sobre todo en clima cálido: a 20–25 °C se puede perder del 50 % al 70 % del potencial de metano.
- La **dilución** excesiva por agua de lavado, que obliga a digestores enormes o lagunas con TRH insuficiente.
- La **temperatura** en lagunas no calefactadas.
- Los **inhibidores**: amoníaco (NAT >~3,4–5 g/L) y ciertos antibióticos (−18 % a −60 % de metano).

### Cited Findings
- Almacenamiento:
  - En purín de engorde almacenado, el metano emitido alcanzó el 50,3 % y el 69,6 % del potencial máximo a 20 °C y 25 °C. Los autores concluyen que debe evitarse almacenar en condiciones cálidas — [Sustainability 2022, 14(16):9934](https://www.mdpi.com/2071-1050/14/16/9934)
  - En tanques se perdió ~1/4 de los ST, SV y C total al final del almacenamiento, aunque la costra superficial redujo la emisión de CH₄ entre 11 y 12 veces (vía resumen de búsqueda; [Influence of treatment techniques…](https://www.researchgate.net/publication/222346697_Influence_of_Treatment_Techniques_for_Pig_Slurry_on_Methane_Emissions_during_Subsequent_Storage)).
  - En los primeros días tras la excreción se emitió <0,3 % del potencial de metano ([Boxmeer et al., J. Environ. Qual. 2026](https://pmc.ncbi.nlm.nih.gov/articles/PMC13129256/)).
  - Los sólidos separados almacenados aeróbicamente pierden masa y rendimiento de metano; en anaerobiosis estricta no ([Biomass & Bioenergy, ScienceDirect](https://www.sciencedirect.com/science/article/abs/pii/S0961953413001451)).
- AgSTAR exige recogida al menos semanal y ST <15 %. Los sistemas de fosa profunda (comunes en el Medio Oeste de EE. UU.) no se usan con biogás salvo que se modifiquen, porque gran parte del potencial se pierde durante el almacenamiento — [AgSTAR 2018](https://www.epa.gov/sites/default/files/2018-06/documents/epa430r18006agstarmarketreport2018.pdf)
- Antibióticos:
  - Rendimientos de metano reducidos un 18–60 % (experimento I) y un 33–55 % (experimento II). Se recomienda excluir del digestor el estiércol de animales con dosis altas. Tilosina y clortetraciclina se asocian a reducciones significativas — [Bioresource Technology 2002, ScienceDirect](https://www.sciencedirect.com/science/article/abs/pii/S0960852401001626)
  - El efecto va del 0 % al 80 % según el antibiótico; la oxitetraciclina no tuvo efecto significativo a las dosis probadas — [BOKU, póster 2013](https://boku.ac.at/fileadmin/data/H05000/H13000/Kooperation_BOKU-U/Poster_StratKoopBOKUU_antibiotics_2013_Bauer.pdf)
- Amoníaco:
  - Umbrales inhibitorios de NAT de 3,4–5,77 g/L, con pérdidas de metano del 39 % al 100 % (Li et al. 2023). Otros umbrales para estiércol porcino: >5 g/L, 4 g/L y ~2,5 g/L en codigestión con biomasa proteica — [Int. J. Environ. Sci. Technol. 2024 (Springer)](https://link.springer.com/article/10.1007/s13762-024-06029-1)
  - La inhibición depende del amoníaco libre (pH y temperatura), por eso el régimen termófilo es más sensible. En digestores de estiércol porcino el NH₃-N puede llegar a ~8.000 mg/L — [Univ. Southampton, revisión](https://eprints.soton.ac.uk/433088/1/ammonia_review_manuscript_Final_accepted_ver.pdf)
- Temperatura y diseño: la producción de metano de las lagunas cubiertas depende del clima local y disminuye con temperaturas bajas. Muchos biodigestores pequeños en Colombia no funcionan o fallan por mal dimensionamiento, montaje, mantenimiento y operación — [Guía MinAmbiente Colombia (2021)](https://economiacircular.minambiente.gov.co/wp-content/uploads/2021/09/guia-biogas-sector-porcicola-ministerio-de-ambiente-desarrollo-sostenible.pdf)
- Dilución: la variabilidad de 4,5 a 14 L/cerdo/d (Embrapa) depende del sistema de bebederos y de lavado — [Embrapa, vía resumen de búsqueda](https://www.alice.cnptia.embrapa.br/alice/bitstream/doc/1115406/1/final9091.pdf); [Konzen/Embrapa](https://www.alice.cnptia.embrapa.br/alice/bitstream/doc/490849/1/Aproveitamentoenergetico.pdf)
- Diferencias de metodología: en el Oeste de Paraná el método IPCC da un 56 % menos de biogás que el otro método (49 frente a 111 M m³/año) — [Embrapa BiogásFert](https://www.embrapa.br/documents/1355242/0/Biog%C3%A1sFert+-+Potencial+te%C3%B3rico+de+produ%C3%A7%C3%A3o+de+biog%C3%A1s+e+energia+el%C3%A9trica+a+partir+da+biomassa+residual+da+suinocultura+da+regi%C3%A3o+oeste+do+Paran%C3%A1.pdf)
- Escala y comercialización: las granjas de Yucatán apoyadas por FIRCO no generan suficiente CH₄ para vender electricidad — [SciELO, Península v13n2](https://www.scielo.org.mx/pdf/peni/v13n2/1870-5766-peni-13-02-235.pdf)

### Inferences
- Una cadena de pérdidas típica: purín almacenado semanas en fosa caliente (−20 % a −50 %), digestor no calefactado o laguna con TRH corta (rendimiento del 50–70 % del BMP), motor con disponibilidad del 85–90 % y quema del excedente en antorcha. El rendimiento eléctrico real puede quedar en el 30–50 % del teórico. Esto explica por qué el escenario "bajo" del apartado 3 (0,10 m³/cerdo/d) es habitual en granjas tropicales con lagunas.
- Buenas prácticas que más recuperan potencial: recoger el purín fresco (vaciado frecuente de fosas), reducir el agua de lavado (raspado, bebederos antidesperdicio), cubrir y calefaccionar el digestor (o al menos operar a >25 °C en el trópico), codigerir con sustratos ricos en carbono para bajar el NAT, y gestionar los antibióticos (separar el purín de lotes tratados).

### Gaps
- No se encontró una cuantificación sistemática de la pérdida de rendimiento por dilución en sí (más allá del efecto en el TRH y el volumen).
- No hay datos regionales de Latinoamérica sobre factor de planta y disponibilidad real de motogeneradores en granjas porcinas.
- No se obtuvieron los factores MCF del IPCC (por temperatura) para digestores y lagunas, que servirían para cuantificar las pérdidas por clima.
