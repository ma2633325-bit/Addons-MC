package com.example.data.catalog

import com.example.R
import com.example.data.model.AddonCategory
import com.example.data.model.AddonItem
import com.example.data.model.BedrockPackKind
import com.example.data.model.PackageFormat

object BedrockCatalogData {

    val items: List<AddonItem> = listOf(
        AddonItem(
            id = "aether-archipelago-world",
            slug = "archipielago_celeste_bedrock",
            title = "Archipiélago Celeste",
            creator = "VoxelForge Studios",
            tagline = "Islas flotantes con portales de esmeralda y mazmorras aéreas",
            description = "Explora un archipiélago completo suspendido entre las nubes con 9 islas principales, puentes colgantes iluminados, cascadas infinitas y un portal antiguo con recompensas únicas para supervivencia y multijugador.",
            category = AddonCategory.WORLDS,
            format = PackageFormat.MCWORLD,
            packKind = BedrockPackKind.WORLD_TEMPLATE,
            bedrockVersion = "1.21.50+",
            minEngineVersion = listOf(1, 21, 0),
            fileSizeLabel = "18.4 MB",
            rating = 4.9,
            downloadsLabel = "248K",
            imageResId = R.drawable.img_hero_world_1797493367921,
            features = listOf(
                "9 islas flotantes conectadas con puentes y torres",
                "Portal rúnico central con teletransporte automático",
                "Aldeas aéreas personalizadas con botín balanceado",
                "Compatible con Realms y mundos multijugador"
            ),
            requirements = listOf(
                "Minecraft Bedrock 1.21.0 o superior",
                "No requiere funciones experimentales activas",
                "Se importa directamente en la pestaña Mundos"
            ),
            changelog = "v2.4 — Se añadieron 2 islas nuevas en el borde norte, iluminación mejorada en cascadas y optimización de chunks para móviles.",
            isFeatured = true,
            isTrending = true
        ),
        AddonItem(
            id = "sakura-luminous-shaders",
            slug = "sakura_luminous_shaders",
            title = "Sakura Luminous Shaders",
            creator = "KuroRender",
            tagline = "Agua cristalina, luz dorada y luciérnagas en biomas de cerezo",
            description = "Pack visual optimizado para RenderDragon que realza los reflejos del agua, suaviza las sombras del atardecer y añade partículas ambientales cálidas en bosques y biomas de cerezo sin sacrificar FPS.",
            category = AddonCategory.SHADERS,
            format = PackageFormat.MCPACK,
            packKind = BedrockPackKind.RESOURCE_PACK,
            bedrockVersion = "1.21.40+",
            minEngineVersion = listOf(1, 21, 0),
            fileSizeLabel = "6.2 MB",
            rating = 4.8,
            downloadsLabel = "312K",
            imageResId = R.drawable.img_addon_biomes_1797493368937,
            features = listOf(
                "Reflejos dinámicos en ríos y lagos",
                "Iluminación volumétrica al amanecer y atardecer",
                "Partículas de luciérnagas y pétalos animados",
                "Perfil ligero a 60 FPS en gama media"
            ),
            requirements = listOf(
                "Minecraft Bedrock 1.21+ (RenderDragon)",
                "Activar en Ajustes > Recursos Globales",
                "Compatible con otros addons de comportamiento"
            ),
            changelog = "v3.1 — Corrección de brillo nocturno en cuevas profundas y nuevo degradado cálido en biomas florales.",
            isTrending = true
        ),
        AddonItem(
            id = "obsidian-dragons-addon",
            slug = "dragones_de_obsidiana",
            title = "Dragones de Obsidiana",
            creator = "MythicCraft Lab",
            tagline = "Domestica 6 dragones elementales con alas de amatista",
            description = "Añade dragones salvajes en picos volcánicos y montañas heladas. Incuba huevos de amatista, domestica tu propia montura aérea y equipa armaduras dracónicas con habilidades especiales.",
            category = AddonCategory.CREATURES,
            format = PackageFormat.MCADDON,
            packKind = BedrockPackKind.COMBINED_ADDON,
            bedrockVersion = "1.21.50+",
            minEngineVersion = listOf(1, 21, 0),
            fileSizeLabel = "11.8 MB",
            rating = 4.9,
            downloadsLabel = "405K",
            imageResId = R.drawable.img_addon_creatures_1797493369580,
            features = listOf(
                "6 especies de dragones con animaciones fluidas",
                "Sistema de incubación, crianza y montura voladora",
                "Armaduras y espadas forjadas con escamas de amatista",
                "Incluye Behavior Pack y Resource Pack en un archivo"
            ),
            requirements = listOf(
                "Minecraft Bedrock 1.21.0 o superior",
                "Activar Pack de Comportamiento y Recursos en el mundo",
                "Recomendado activar Funciones de Creador"
            ),
            changelog = "v1.9 — Nuevo Dragón de Aurora Boreal, controles de vuelo más suaves y balance de daño en supervivencia.",
            isTrending = true
        ),
        AddonItem(
            id = "redstone-foundry-tech",
            slug = "forja_redstone_industrial",
            title = "Forja Redstone Industrial",
            creator = "CopperGear Works",
            tagline = "Engranajes de cobre, núcleos de esmeralda y mesas automatizadas",
            description = "Convierte tu base en un taller steampunk completamente funcional con tuberías de cobre, generadores de energía cristalina, hornos ultrarrápidos y estaciones de crafteo inteligente.",
            category = AddonCategory.SURVIVAL,
            format = PackageFormat.MCADDON,
            packKind = BedrockPackKind.COMBINED_ADDON,
            bedrockVersion = "1.21.20+",
            minEngineVersion = listOf(1, 21, 0),
            fileSizeLabel = "9.5 MB",
            rating = 4.7,
            downloadsLabel = "164K",
            imageResId = R.drawable.img_addon_tech_1797493368874,
            features = listOf(
                "Más de 28 máquinas y bloques mecánicos funcionales",
                "Núcleo de esmeralda para alimentar tu taller",
                "Recetas 100% integradas en supervivencia",
                "Guía rápida de crafteo dentro del juego"
            ),
            requirements = listOf(
                "Minecraft Bedrock 1.21.0 o superior",
                "Activar ambos packs al crear o editar el mundo",
                "Funciona sin pérdida de rendimiento en servidores"
            ),
            changelog = "v2.0 — Añadido banco holográfico de recetas, tuberías verticales y soporte para cobre oxidado.",
            isTrending = true
        ),
        AddonItem(
            id = "atelier-furniture-pack",
            slug = "atelier_muebles_modernos",
            title = "Atelier Muebles y Taller",
            creator = "BlockDesign Co.",
            tagline = "Más de 90 muebles interactivos: librerías, lámparas y mesas",
            description = "Decora casas medievales, estudios de alquimia o interiores modernos con muebles con colisión real, lámparas encendibles, sillas utilizables y estanterías con variantes de madera.",
            category = AddonCategory.FURNITURE,
            format = PackageFormat.MCPACK,
            packKind = BedrockPackKind.BEHAVIOR_PACK,
            bedrockVersion = "1.21.0+",
            minEngineVersion = listOf(1, 21, 0),
            fileSizeLabel = "4.8 MB",
            rating = 4.8,
            downloadsLabel = "219K",
            imageResId = R.drawable.img_addon_tech_1797493368874,
            features = listOf(
                "90+ piezas de mobiliario interactivo y decorativo",
                "Crafteo sencillo desde la cortadora de piedra",
                "Lámparas cálidas que emiten luz dinámica",
                "Sin entidades pesadas: cero lag en interiores"
            ),
            requirements = listOf(
                "Minecraft Bedrock 1.20.80 o superior",
                "Compatible con packs de texturas estándar"
            ),
            changelog = "v4.2 — Se incorporó colección de estudio steampunk con escritorios de roble oscuro y faroles colgantes."
        ),
        AddonItem(
            id = "biomes-overgrown-pack",
            slug = "biomas_vivos_plus",
            title = "Biomas Vivos Plus",
            creator = "SylvanVoxel",
            tagline = "Renueva bosques, ríos y praderas con flora y faroles artesanales",
            description = "Expande la generación natural de tu mundo con arboledas de cerezo gigantes, riachuelos de piedras musgosas, faroles rústicos y variaciones estacionales de vegetación.",
            category = AddonCategory.TEXTURES,
            format = PackageFormat.MCPACK,
            packKind = BedrockPackKind.RESOURCE_PACK,
            bedrockVersion = "1.21.0+",
            minEngineVersion = listOf(1, 21, 0),
            fileSizeLabel = "7.1 MB",
            rating = 4.7,
            downloadsLabel = "142K",
            imageResId = R.drawable.img_addon_biomes_1797493368937,
            features = listOf(
                "Texturas 32x nítidas fieles al estilo original",
                "Hojas frondosas 3D y pasto con relieves suaves",
                "Agua translúcida con reflejos naturales",
                "Interfaz limpia con iconos minimalistas"
            ),
            requirements = listOf(
                "Minecraft Bedrock 1.20.60 o superior",
                "Activar en Recursos Globales o por mundo"
            ),
            changelog = "v1.6 — Actualizado con soporte para bloques de toba labrada y nuevas flores del bioma de cerezo."
        ),
        AddonItem(
            id = "skyblock-portals-world",
            slug = "skyblock_portales_evolucion",
            title = "SkyBlock Portales Pro",
            creator = "CloudSeed",
            tagline = "Supervivencia en islas flotantes con progresión por portales",
            description = "Un desafío clásico reinventado: comienza en una isla compacta, desbloquea portales hacia biomas flotantes temáticos y completa más de 40 objetivos progresivos solo o con amigos.",
            category = AddonCategory.WORLDS,
            format = PackageFormat.MCWORLD,
            packKind = BedrockPackKind.WORLD_TEMPLATE,
            bedrockVersion = "1.21.50+",
            minEngineVersion = listOf(1, 21, 0),
            fileSizeLabel = "14.2 MB",
            rating = 4.8,
            downloadsLabel = "189K",
            imageResId = R.drawable.img_hero_world_1797493367921,
            features = listOf(
                "12 biomas flotantes desbloqueables por portales",
                "Sistema de logros y tienda equilibrada integrada",
                "Generador de minerales mejorado sin comandos",
                "Ideal para partidas cooperativas en LAN o Realms"
            ),
            requirements = listOf(
                "Minecraft Bedrock 1.21.0 o superior",
                "Importación automática directa a la lista de mundos"
            ),
            changelog = "v2.8 — Añadida isla de cámaras de prueba y ajuste en la tasa de aparición de amatista."
        ),
        AddonItem(
            id = "bosses-of-basalt-addon",
            slug = "jefes_del_basalto",
            title = "Jefes del Basalto",
            creator = "NetherPeak",
            tagline = "4 jefes épicos con arenas volcánicas y armas legendarias",
            description = "Pon a prueba tu equipo de netherita enfrentando guardianes de obsidiana, golems de magma y espectros de cristal que custodian reliquias con encantamientos únicos.",
            category = AddonCategory.CREATURES,
            format = PackageFormat.MCPACK,
            packKind = BedrockPackKind.BEHAVIOR_PACK,
            bedrockVersion = "1.21.30+",
            minEngineVersion = listOf(1, 21, 0),
            fileSizeLabel = "8.9 MB",
            rating = 4.6,
            downloadsLabel = "127K",
            imageResId = R.drawable.img_addon_creatures_1797493369580,
            features = listOf(
                "4 jefes con ataques por fases y barras de vida",
                "Altares de invocación crafteables en supervivencia",
                "Armas con habilidades activas al mantener pulsado",
                "Dificultad escalable según el número de jugadores"
            ),
            requirements = listOf(
                "Minecraft Bedrock 1.21.0 o superior",
                "Activar Pack de Comportamiento en el mundo"
            ),
            changelog = "v1.4 — Nuevo efecto de partículas de aura púrpura y corrección de hitbox del Guardián de Basalto."
        ),
        AddonItem(
            id = "survival-backpack-tools",
            slug = "mochilas_y_herramientas_plus",
            title = "Mochilas y Supervivencia+",
            creator = "CraftUtility",
            tagline = "Mochilas portátiles, talado rápido y brújula de biomas",
            description = "Mejora tu calidad de vida en supervivencia sin romper el equilibrio del juego: mochilas tintables de 27 espacios, tala completa de árboles al agacharte y brújula buscadora de estructuras.",
            category = AddonCategory.SURVIVAL,
            format = PackageFormat.MCPACK,
            packKind = BedrockPackKind.BEHAVIOR_PACK,
            bedrockVersion = "1.21.50+",
            minEngineVersion = listOf(1, 21, 0),
            fileSizeLabel = "2.4 MB",
            rating = 4.9,
            downloadsLabel = "520K",
            imageResId = R.drawable.img_addon_tech_1797493368874,
            features = listOf(
                "Mochilas portátiles en 16 colores crafteables",
                "Tala de árboles completa al usar hacha agachado",
                "Brújula de exploración para biomas y aldeas",
                "Ultra ligero y compatible con logros en mundos locales"
            ),
            requirements = listOf(
                "Minecraft Bedrock 1.20.80 o superior",
                "Funciona con casi cualquier otro addon instalado"
            ),
            changelog = "v5.0 — Soporte nativo para 1.21.50 y mejora visual al abrir la mochila en pantallas táctiles."
        ),
        AddonItem(
            id = "aurora-night-sky-pack",
            slug = "cielo_aurora_hd",
            title = "Cielo Aurora Boreal HD",
            creator = "LumaPixel",
            tagline = "Noches estrelladas con auroras animadas y luna nítida",
            description = "Transforma las noches de tu mundo con auroras boreales turquesa y violeta, constelaciones detalladas y nubes estilizadas que mantienen una fluidez excelente en cualquier teléfono.",
            category = AddonCategory.SHADERS,
            format = PackageFormat.MCPACK,
            packKind = BedrockPackKind.RESOURCE_PACK,
            bedrockVersion = "1.20.80+",
            minEngineVersion = listOf(1, 20, 80),
            fileSizeLabel = "3.9 MB",
            rating = 4.8,
            downloadsLabel = "198K",
            imageResId = R.drawable.img_addon_creatures_1797493369580,
            features = listOf(
                "Cubemap nocturno de alta resolución con auroras",
                "Fases lunares detalladas y amaneceres vibrantes",
                "Cero impacto en batería o temperatura del dispositivo",
                "100% compatible con mundos ya creados"
            ),
            requirements = listOf(
                "Minecraft Bedrock 1.20.80 o superior",
                "Activar en Recursos Globales"
            ),
            changelog = "v1.3 — Suavizado de transición entre atardecer y aurora nocturna."
        )
    )

    fun findById(id: String): AddonItem? = items.firstOrNull { it.id == id }
}
