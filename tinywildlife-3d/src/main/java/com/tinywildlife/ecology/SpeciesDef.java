package com.tinywildlife.ecology;

import com.tinywildlife.creature.Anatomy;
import com.tinywildlife.creature.Behavior;
import java.util.List;
import java.util.function.Predicate;
import net.minecraft.core.Holder;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Una especie, ya validada. cave y hang van juntos en las que cuelgan de un hilo en cuevas (behavior dangler); una
 * saltadora de cueva (behavior hopper) lleva cave sin hang. ambush en las emboscadoras (behavior ambusher), flyer en las voladoras (behavior flyer) y hopper en las
 * saltadoras (behavior hopper); en el resto son null.
 */
public record SpeciesDef(
        ResourceLocation id,
        Behavior behavior,
        Anatomy anatomy,
        float bodyLength,
        Predicate<Holder<Biome>> biomes,
        Predicate<BlockState> grounds,
        Spawn spawn,
        Activity activity,
        Pace pace,
        Climb climb,
        Altitude altitude,
        Cave cave,
        Hang hang,
        Ambush ambush,
        Flyer flyer,
        Hopper hopper,
        Butterfly butterfly,
        Moth moth,
        Bumblebee bumblebee,
        Dragonfly dragonfly,
        Damselfly damselfly,
        Firefly firefly,
        boolean prey,
        List<VarietyDef> varieties) {

    /**
     * Mariposa (behavior butterfly; null en el resto). flight: vuelo comun; wings: angulos del aleteo; diet: que busca y cuanto come;
     * warmth: calor corporal; courtship: el cortejo en espiral; alertRunRadius: radio de alerta con el jugador corriendo. varieties:
     * los datos de la tabla del documento por id de variedad (cada variedad del JSON tiene la suya).
     */
    public record Butterfly(ButterflyFlight flight, ButterflyWings wings, Diet diet, Warmth warmth, Courtship courtship,
                            float alertRunRadius, java.util.Map<String, ButterflyVariety> varieties) {
    }

    /**
     * turnMax: giro maximo por tick (rad). speedSmoothing: suavizado de la velocidad. zigzag: desvio (rad) que se sortea cada
     * zigzagMin..zigzagMax ticks. pulse: impulso (fraccion) con la fase del aleteo. collisionTurn: giro al chocar (rad). flee: factor
     * de velocidad, zigzag (rad) y duracion de la huida.
     */
    public record ButterflyFlight(float turnMax, float speedSmoothing, int zigzagMin, int zigzagMax, float zigzag, float pulse,
                                  float collisionTurnMin, float collisionTurnMax, float fleeFactor, float fleeZigzag,
                                  int fleeMin, int fleeMax) {
    }

    /**
     * Angulos (rad, positivo = arriba): up y down del golpe, downstroke (fraccion del ciclo que dura la bajada), glide (V del planeo),
     * rest (cerradas), bask (planas al sol). outerLag y hindLag: atraso (ciclos) de la franja exterior y de las traseras.
     * amplitudeJitter (fraccion), asymmetry (rad) y sweep (rad): variacion golpe a golpe. freqSmoothing: suavizado del cambio de
     * frecuencia por tick. feedFreq y feedAmplitude: factores posada en flor.
     */
    public record ButterflyWings(float up, float down, float downstroke, float glide, float rest, float bask, float outerLag,
                                 float hindLag, float amplitudeJitter, float asymmetry, float sweep, float freqSmoothing,
                                 float feedFreq, float feedAmplitude) {
    }

    /** Dieta: flores, fruta (morfo) y donde se posa la frutera sin objetivo. samples al azar en radius; memory destinos recordados. */
    public record Diet(Predicate<BlockState> flowers, Predicate<BlockState> fruit, Predicate<BlockState> fruitRoost,
                       int samples, float radius, int memory, int feedMin, int feedMax, int fruitFeedMin, int fruitFeedMax) {
    }

    /** Calor por tick: gana sunGain posada al sol, pierde shadeLoss (por coldFactor si el bioma es frio); vuela con mas de flyMin. */
    public record Warmth(float sunGain, float shadeLoss, float coldFactor, float flyMin, float spawnMin, float spawnMax,
                         int skyLight) {
    }

    /**
     * Cortejo: chequeo cada checkTicks con chance; pareja a partnerRadius; helice de helixRadius girando spin rad/tick; sube
     * rise bloques en ticks; minWarmth; maxPairs activos; freqFactor del aleteo; un segundo macho se suma a joinRadius.
     */
    public record Courtship(int checkTicks, float chance, float partnerRadius, float helixRadius, float spin, float riseMin,
                            float riseMax, int ticksMin, int ticksMax, float minWarmth, int maxPairs, float freqFactor,
                            float joinRadius) {
    }

    /**
     * Una fila de la tabla: envergadura (S), crucero (bloques/tick), altura sobre el suelo (bloques), aleteo (Hz), planeo
     * (probabilidad relativa), dieta de fruta y temperatura minima del bioma.
     */
    public record ButterflyVariety(float span, float cruise, float altitudeMin, float altitudeMax, float flapMin, float flapMax,
                                   float glide, boolean fruit, float minTemperature) {
    }

    /**
     * Polilla (behavior moth; null en el resto). Lleva tambien butterfly (vuelo, alas, dieta y tabla de variedades) con warmth y
     * courtship en null: son nocturnas y no cortejan. light: atraccion por gradiente de luz de bloque; orbit: vuelo transversal
     * alrededor de la fuente; flash: destello del tigre; varieties: lo propio de cada variedad.
     */
    public record Moth(MothLight light, MothOrbit orbit, Flash flash, java.util.Map<String, MothVariety> varieties) {
    }

    /**
     * Cada checkTicks mira la luz de bloque a probeDistance en las 6 direcciones. Con luz actual >= minLevel y un vecino mas
     * brillante, mezcla el rumbo hacia el con attract (attractNoDiet en las que no comen); con >= orbitLevel pasa a orbitar.
     * range: tope de distancia desde el punto donde empezo a seguir la luz.
     */
    public record MothLight(int checkTicks, int probeDistance, int minLevel, int orbitLevel, float attract, float attractNoDiet,
                            float range) {
    }

    /**
     * Orbita: el angulo entre el rumbo y la direccion a la fuente baja de angleStart a angleEnd (rad) en tighten ticks; radio final
     * radiusMin..radiusMax; vuela below bloques por debajo de la fuente. Dura ticksMin..ticksMax; luego cooldown sin volver.
     * maxPerSource polillas por fuente (a sourceRadius). restChance por tick de posarse cerca (restMin..restMax ticks).
     * panicFactor y alertFactor: deslumbradas, reaccionan mas tarde.
     */
    public record MothOrbit(float angleStart, float angleEnd, int tighten, float radiusMin, float radiusMax, float below,
                            int ticksMin, int ticksMax, int cooldownMin, int cooldownMax, int maxPerSource, float sourceRadius,
                            float restChance, int restMin, int restMax, float panicFactor, float alertFactor) {
    }

    /** Destello del tigre al asustarse: ticksMin..ticksMax con las delanteras arriba (foreUp rad) y barridas atras (foreBack rad). */
    public record Flash(int ticksMin, int ticksMax, float foreUp, float foreBack) {
    }

    /**
     * Variedad de polilla: flatRest (alas planas posada; si no, en techo), girth (grosor del cuerpo), eats (busca flores),
     * hover (come suspendida, aleteo vibrado), proboscis (largo en S; 0 sin), flash (destello al huir).
     */
    public record MothVariety(boolean flatRest, float girth, boolean eats, boolean hover, float proboscis, boolean flash) {
    }

    /**
     * Abejorro (behavior bumblebee; null en el resto). Lleva tambien butterfly (vuelo base, alas, dieta y tabla de variedades) sin
     * warmth ni courtship. flight: vuelo pesado; flowers: constancia y preferencia; buzz: zumbido de polinizacion; threat: amenaza
     * posado; pollen: color del polen por bloque de flor (pollenDefault si no esta).
     */
    public record Bumblebee(BeeFlight flight, BeeFlowers flowers, Buzz buzz, Threat threat,
                            java.util.Map<net.minecraft.world.level.block.Block, Integer> pollen, int pollenDefault) {
        public int pollenColor(BlockState state) {
            Integer color = pollen.get(state.getBlock());
            return color == null ? pollenDefault : color;
        }
    }

    /**
     * accel y brake: suavizado de la velocidad al acelerar y al frenar (por tick). arc: arco lateral (bloques) del trayecto entre flores.
     * hover: ticks suspendida antes de posarse. takeoffDip: cuanto baja al despegar, en dipTicks. homeSpeed (bl/tick) y la distancia a
     * la que se elimina volviendo al nido: homeFar siempre, homeHidden fuera de vista.
     */
    public record BeeFlight(float accel, float brake, float arc, int hoverMin, int hoverMax, float takeoffDip, int dipTicks,
                            float homeSpeed, float homeFar, float homeHidden) {
    }

    /**
     * Peso de una flor: constancy si es del mismo tipo que la anterior (mientras dura la racha de streakMin..streakMax visitas),
     * favoredFactor si es de las favoritas (azules y violetas). claimTicks: una flor visitada queda marcada (FlowerClaims).
     * load: lo que suma cada visita a la carga (con 1 vuelve al nido).
     */
    public record BeeFlowers(float constancy, float favoredFactor, Predicate<BlockState> favored, int streakMin, int streakMax,
                             int claimTicks, float loadMin, float loadMax) {
    }

    /** Rafagas por visita (burstsMin..burstsMax de ticksMin..ticksMax): siempre en flores altas, con chance en las demas. */
    public record Buzz(int burstsMin, int burstsMax, int ticksMin, int ticksMax, float chance) {
    }

    /** Amenaza posado: dentro de radius (crouchRadius agachado) levanta la pata del medio ticks; si el jugador sigue, huye. */
    public record Threat(float radius, float crouchRadius, int ticks) {
    }

    /**
     * Libelula (behavior dragonfly; null en el resto). Lleva tambien butterfly (alas, tabla de variedades y huida) sin warmth ni
     * courtship. flight: vuelo de frenado en seco; territory: machos territoriales, patrulla y persecucion; hunt: salidas de caza desde
     * la percha; oviposit y guard: puesta de la hembra y guardia del macho; water: regla de agua dulce; perches: donde se posa.
     */
    public record Dragonfly(DragonFlight flight, Territory territory, Hunt hunt, Oviposit oviposit, Guard guard, Water water,
                            Predicate<BlockState> perches) {
    }

    /**
     * accel y brake: suavizado de la velocidad (por tick) al acelerar y al frenar. turnPatrol y turnFast: giro maximo por tick (rad)
     * en patrulla y en caza o persecucion. patrolSpeed y fleeSpeed (bl/tick). waterAltitude: altura sobre el agua (la de tierra esta
     * en la tabla de butterfly). hiddenDistance: de noche o con lluvia se elimina posada mas alla de esta distancia o fuera de vista.
     */
    public record DragonFlight(float accel, float brake, float turnPatrol, float turnFast, float patrolSpeed, float fleeSpeed,
                               float waterAltitudeMin, float waterAltitudeMax, float hiddenDistance) {
    }

    /**
     * Territorio de los machos (maleShare de los individuos son machos): radio radiusMin..radiusMax. Patrulla: centro sobre el agua y
     * dos extremos a reachMin..reachMax bloques entre si, con suspension de endHoverMin..endHoverMax ticks en cada extremo; dura
     * patrolMin..patrolMax ticks (por restlessness). Persecucion a chaseSpeed por chaseMin..chaseMax ticks, maxChases a la vez.
     */
    public record Territory(float radiusMin, float radiusMax, float maleShare, float reachMin, float reachMax, int endHoverMin,
                            int endHoverMax, int patrolMin, int patrolMax, float chaseSpeed, int chaseMin, int chaseMax,
                            int maxChases) {
    }

    /**
     * Caza desde la percha: posada perchMin..perchMax ticks (por restlessness); cada preyEveryMin..preyEveryMax ticks aparece una presa
     * (PhantomPrey) a sallyMin..sallyMax bloques y preyHeightMin..preyHeightMax sobre la superficie, que deriva preyDrift bl/tick.
     * Sale a sallySpeed con intercepcion; la alcanza con success; suspendida pauseTicks; vaiven de settleMin..settleMax antes de posarse.
     */
    public record Hunt(float sallyMin, float sallyMax, float sallySpeed, int perchMin, int perchMax, int preyEveryMin, int preyEveryMax,
                       float success, int pauseTicks, int settleMin, int settleMax, float preyDrift, float preyHeightMin,
                       float preyHeightMax) {
    }

    /**
     * Puesta: la hembra posada sale con chance por chequeo hacia agua a searchRadius (peso x territoryBias cerca de un territorio);
     * vuela a height sobre el agua y toca la superficie cada dipMin..dipMax ticks durante durationMin..durationMax.
     */
    public record Oviposit(float chance, float searchRadius, float territoryBias, float height, int dipMin, int dipMax, int durationMin,
                           int durationMax) {
    }

    /** Guardia: macho territorial con una hembra poniendo a radius; queda a distance de ella y a height sobre el agua. */
    public record Guard(float radius, float distance, float height) {
    }

    /** Agua dulce a maxDistance bloques del punto de aparicion; los biomas excluded (oceano, playa) no cuentan. */
    public record Water(int maxDistance, Predicate<Holder<Biome>> excluded) {
    }

    /**
     * Damisela (behavior damselfly; null en el resto). Lleva butterfly sin warmth ni courtship, como la libelula, y reusa Hunt y Water.
     * maleShare: parte de machos (todos territoriales desde su percha); territoryPerchHeight: los machos prefieren perchas a esta altura
     * o menos sobre el agua. flight: revoloteo flojo; display: exhibicion entre machos; oviposit: puesta posada; guard: el macho posado
     * cerca; restFold: alas plegadas en reposo; perches: donde se posa.
     */
    public record Damselfly(DamselFlight flight, float maleShare, float territoryPerchHeight, Hunt hunt, Display display,
                            DamselOviposit oviposit, float guardRadius, float guardDistance, RestFold restFold, Water water,
                            Predicate<BlockState> perches) {
    }

    /**
     * accel y brake: suavizado de la velocidad; turnMax: giro maximo por tick (rad); flutterSpeed y fleeSpeed (bl/tick); flutterMin..
     * flutterMax: largo de un revoloteo entre perchas (bloques); bob: oscilacion de altura en vuelo (bl, con ruido); hiddenDistance:
     * de noche o con lluvia se elimina posada mas alla de esta distancia o fuera de vista.
     */
    public record DamselFlight(float accel, float brake, float turnMax, float flutterSpeed, float fleeSpeed, float flutterMin,
                               float flutterMax, float bob, float hiddenDistance) {
    }

    /** Exhibicion: otro macho de su variedad a radius; aleteo rapido y cabeceo del abdomen (+-abdomenSwing rad) ticksMin..ticksMax. */
    public record Display(float radius, int ticksMin, int ticksMax, float abdomenSwing) {
    }

    /**
     * Puesta posada: la hembra sale con chance por chequeo hacia una planta (plants) a searchRadius, a no mas de 1 bloque del agua y
     * cerca (maleRadius) de un macho territorial si lo hay; queda con la punta del abdomen hundida durationMin..durationMax ticks,
     * con una onda cada rippleEvery ticks.
     */
    public record DamselOviposit(float chance, float searchRadius, float maleRadius, int durationMin, int durationMax, int rippleEvery,
                                 Predicate<BlockState> plants) {
    }

    /**
     * Alas plegadas en reposo: suben lift rad y se barren sweep rad hacia atras sobre el abdomen. Las variedades de openVarieties las
     * abren de a ratos posadas: con openChance por chequeo, openMin..openMax ticks.
     */
    public record RestFold(float lift, float sweep, java.util.Set<String> openVarieties, float openChance, int openMin, int openMax) {
    }

    /**
     * Luciernaga (behavior firefly; null en el resto). Sin bloque butterfly: vuelo, luz y destello propios. femaleShare: parte de
     * hembras (solo variedades con females); lightAvoidFrom..lightDimTo: luz de bloque que esquiva y que la apaga; swarmPull y
     * swarmMax: atraccion al centroide de su celda (variedades que sincronizan); dawnActivity: por debajo de esta actividad se posa
     * sin luz y se va fuera de vista; perches: donde se posan las hembras; varieties: la tabla del documento por id.
     */
    public record Firefly(FireflyFlight flight, float femaleShare, int lightAvoidFrom, int lightDimTo, int lightCheckTicks,
                          float swarmPull, float swarmMax, Envelope envelope, JArc jArc, Drop drop, float dawnActivity,
                          Dialogue dialogue, Sync sync, Habitat habitat, Predicate<BlockState> perches,
                          java.util.Map<String, FireflyVariety> varieties) {
    }

    /** accel y brake: suavizado de la velocidad; turnMax: giro maximo por tick (rad); hiddenDistance: fuera de vista al amanecer. */
    public record FireflyFlight(float accel, float brake, float turnMax, float hiddenDistance) {
    }

    /** Envolvente del destello (ms): subida lineal riseMin..riseMax, caida exponencial fallMin..fallMax; jitter de toda duracion. */
    public record Envelope(int riseMin, int riseMax, int fallMin, int fallMax, float jitter) {
    }

    /** Arco en J: baja down bl/tick los downTicks antes del destello y sube up bl/tick los upTicks desde que empieza. */
    public record JArc(float down, int downTicks, float up, int upTicks) {
    }

    /** Caida de susto: la luz se apaga en fadeTicks, cae con gravity bl/tick2 y queda quieta stillMin..stillMax ticks. */
    public record Drop(int fadeTicks, float gravity, int stillMin, int stillMax) {
    }

    /**
     * Dialogo: el macho consulta hembras a radius; cada una responde con answerChance un destello tras delayMin..delayMax ms y queda
     * refractory ticks sin responder. Hasta clusterCap machos por hembra; aterrizan a landMin..landMax bl de ella, stayMin..stayMax
     * ticks; despues ella no responde femaleRest ticks.
     */
    public record Dialogue(float radius, float answerChance, int delayMin, int delayMax, int refractory, int clusterCap,
                           float landMin, float landMax, int stayMin, int stayMax, int femaleRest) {
    }

    /** Sincronia (Kuramoto por celda de cell bloques): coupling rad/tick, periodo periodMin..periodMax s (+-periodJitter), salteo. */
    public record Sync(float cell, float coupling, float periodMin, float periodMax, float periodJitter, float skipChance) {
    }

    /** Aparicion: x plantFactor con plants a plantRadius; x waterFactor con agua a waterRadius (solo waterVarieties). */
    public record Habitat(Predicate<BlockState> plants, int plantRadius, float plantFactor, int waterRadius, float waterFactor,
                          java.util.Set<String> waterVarieties) {
    }

    /** Una variedad: color de la luz (0 a 1), patron, crucero (bl/tick), altura sobre el suelo, tope local y temperatura minima. */
    public record FireflyVariety(float red, float green, float blue, Pattern pattern, float cruise, float altitudeMin,
                                 float altitudeMax, int localCap, float minTemperature, boolean females, boolean jArc,
                                 boolean sync) {
    }

    public enum PatternKind { SINGLE, BURST, GLOW }

    /**
     * Patron de luz (ms). SINGLE: un destello flashMin..flashMax y oscuridad darkMin..darkMax. BURST: countMin..countMax destellos
     * de flash ms cada spacing ms y oscuridad. GLOW: brillo fijo flash ms con pulso +-pulse y pausa dark ms. riseMin..fallMax: la
     * envolvente propia (0 = la comun).
     */
    public record Pattern(PatternKind kind, int flashMin, int flashMax, int countMin, int countMax, int spacing, int darkMin,
                          int darkMax, float pulse, int riseMin, int riseMax, int fallMin, int fallMax) {
    }

    public record Spawn(
            float weight,
            int localRadius,
            int localCap,
            float minSpacing,
            int minDistance,
            int maxDistance,
            int intervalTicks) {
    }

    /**
     * Emboscadora. buriedChance: probabilidad de nacer enterrada (si no, nace activa). detectRadius: a que distancia
     * nota al jugador estando enterrada (agachado no lo nota). minColumn: bloques de suelo
     * permitido seguidos hacia abajo (contando el de la punta) para aparecer. waterRadius y waterHeight: no aparece con
     * agua a esa distancia en horizontal (cuadrado) ni a esa en vertical. patienceMin y patienceMax: rango de la
     * paciencia de cada individuo (multiplica el tiempo enterrada).
     */
    public record Ambush(
            float buriedChance,
            float detectRadius,
            int minColumn,
            int waterRadius,
            int waterHeight,
            float patienceMin,
            float patienceMax) {
    }

    /** Actividad (0 a 1) en cuatro momentos del dia; entre medio se suaviza. */
    public record Activity(float dawn, float day, float dusk, float night, float rain) {
        private static final float TICKS_PER_SEGMENT = 6000f;

        public float at(long dayTime, float rainLevel) {
            // tick 0 es el amanecer; cada 6000 ticks se pasa al siguiente momento
            float t = (dayTime % 24000L) / TICKS_PER_SEGMENT;
            int segment = (int) t;
            float f = t - segment;
            float smooth = f * f * (3f - 2f * f);
            float from = key(segment);
            float to = key((segment + 1) % 4);
            float base = from + (to - from) * smooth;
            return base * (1f - rainLevel * (1f - rain));
        }

        private float key(int index) {
            return switch (index) {
                case 0 -> dawn;
                case 1 -> day;
                case 2 -> dusk;
                default -> night;
            };
        }
    }

    /**
     * Trepado. chance: moneda al toparse con una pared mientras merodea; fleeChance: lo mismo al huir.
     * maxHeight: bloques sobre el suelo de origen. surfaces/excluded: que bloques se pueden trepar.
     */
    public record Climb(
            float chance,
            float fleeChance,
            float maxHeight,
            boolean ceiling,
            float speedFactor,
            Predicate<BlockState> surfaces,
            Predicate<BlockState> excluded) {
    }

    /**
     * Franja de altura (Y) donde vive. Fuera de min_y..max_y no aparece; a "fade" bloques de cada borde la
     * probabilidad sube de a poco hasta el maximo, asi no hay un corte duro.
     */
    public record Altitude(int minY, int maxY, int fade) {
        public static final Altitude ANY = new Altitude(Integer.MIN_VALUE, Integer.MAX_VALUE, 0);

        public float weight(double y) {
            if (y < minY || y > maxY) {
                return 0f;
            }
            if (fade <= 0) {
                return 1f;
            }
            float t = Math.min(1f, (float) (Math.min(y - minY, maxY - y) / fade));
            return t * t * (3f - 2f * t);
        }
    }

    /**
     * Donde cuenta como cueva. minDepth: bloques del techo bajo la superficie. maxBlockLight: luz de bloque
     * maxima en el lugar (una antorcha las ahuyenta). ceilingScan: cuantos bloques hacia arriba se busca techo.
     * Los tres pesos reparten como aparece: ya colgando de un hilo, pegada al techo, o caminando por el piso.
     */
    public record Cave(int minDepth, int maxBlockLight, int ceilingScan,
                       float hangWeight, float perchWeight, float groundWeight) {
    }

    /**
     * El hilo. Cuelga entre minDrop y maxDrop bloques bajo el techo, y nunca queda a menos de clearance bloques del
     * piso (cada individuo sortea el suyo entre clearanceMin y clearanceMax). perch: ticks quieta en el techo.
     * startle: cuanto se deja caer de golpe ante un susto. Velocidades del largo, en bloques por tick: rappel
     * tranquilo, caida del susto y subida.
     */
    public record Hang(
            float minDrop,
            float maxDrop,
            float clearanceMin,
            float clearanceMax,
            int perchMin,
            int perchMax,
            float startleMin,
            float startleMax,
            float rappelSpeed,
            float startleSpeed,
            float reelSpeed) {
    }

    public record Pace(
            int stalkMin,
            int stalkMax,
            int burstMin,
            int burstMax,
            int pauseMin,
            int pauseMax,
            float prowlSpeed,
            float dashSpeed,
            float fleeSpeed,
            float alertRadius,
            float panicRadius) {
    }

    /**
     * Voladora. wetBiomes: los biomas humedos; dryWeight y wetWeight (0 a 1): probabilidad de que un intento de aparicion
     * prospere en un bioma seco y en uno humedo. coldBelow, warmFrom y coldFloor: la temperatura del bioma baja el peso (por
     * debajo de coldBelow queda en coldFloor, desde warmFrom no cambia, entre medio sube parejo). waterRadius, waterHeight y
     * waterBoost: con agua cerca (cuadrado de lado 2 * radius + 1, height bloques arriba y abajo) el peso se multiplica, con tope en 1.
     * groupChance, groupMax y groupRadius: probabilidad de salir en grupo, tamano maximo del grupo y distancia maxima al primero.
     */
    public record Flyer(
            Predicate<Holder<Biome>> wetBiomes,
            float dryWeight,
            float wetWeight,
            float coldBelow,
            float warmFrom,
            float coldFloor,
            int waterRadius,
            int waterHeight,
            float waterBoost,
            float groupChance,
            int groupMax,
            float groupRadius,
            Nerves nerves,
            Flight flight) {
    }

    /**
     * Rango del nerviosismo de los individuos. fleeDistance: bloques a los que despega si algo se acerca. approachSpeed:
     * bloques por tick de acercamiento a partir de los cuales despega (cuanto mas nerviosa, menor). takeoffPerSecond: cuantas
     * veces por segundo despega sin motivo aparente.
     */
    public record Nerves(
            float fleeDistanceMin,
            float fleeDistanceMax,
            float approachSpeedMin,
            float approachSpeedMax,
            float takeoffMin,
            float takeoffMax) {
    }

    /**
     * Vuelo. altitude: bloques sobre la superficie de abajo que cada individuo prefiere (entre min y max). turn: cada cuantos ticks
     * cambia de rumbo. flight: cuanto dura un vuelo antes de decidir. orbitChance: probabilidad de que el fin del vuelo sea una orbita
     * en vez de un aterrizaje; orbitRadius y orbit: radio (bloques) y duracion de esa orbita.
     */
    public record Flight(
            float altitudeMin,
            float altitudeMax,
            int turnMin,
            int turnMax,
            int flightMin,
            int flightMax,
            float orbitChance,
            float orbitRadiusMin,
            float orbitRadiusMax,
            int orbitMin,
            int orbitMax) {
    }

    /**
     * Saltadora (el grillo). jump: alcance, altura y agachada previa de un salto. freezeMin y freezeMax: ticks quieto antes de huir.
     * chain: la cadena de saltos de la huida. song: el canto. nerves: rango de nerviosismo de los individuos. sneakFactor: cuanto
     * se achican los radios de huida y de silencio con el jugador agachado. stillIgnoreDistance: un jugador quieto mas lejos que
     * esto se ignora. group: probabilidad de salir en grupo, tamano maximo y distancia maxima al primero. biomeWeights: probabilidad
     * (0 a 1) de que un intento de aparicion prospere en cada bioma.
     */
    public record Hopper(
            Jump jump,
            int freezeMin,
            int freezeMax,
            FleeChain chain,
            Song song,
            HopperNerves nerves,
            float sneakFactor,
            float stillIgnoreDistance,
            Group group,
            BiomeWeights biomeWeights,
            Glide glide,
            String sounds) {
    }

    /**
     * Salto balistico: alcance horizontal y altura en bloques, agachada previa en ticks y gravedad en bloques por tick al cuadrado.
     * El salto de escalon (un bloque que le corta el paso) sube stepRiseMax como mucho y se pasa del borde entre liftMin y liftMax.
     */
    public record Jump(float reachMin, float reachMax, float heightMin, float heightMax, int crouchMin, int crouchMax,
                       float gravity, float stepRiseMax, float stepLiftMin, float stepLiftMax, float stepReachMin,
                       float stepReachMax) {
    }

    /** Huida en cadena: cuantos saltos y cuanto se desvia (radianes) a cada lado de la recta que se aleja del jugador. */
    public record FleeChain(int jumpsMin, int jumpsMax, float zigzag) {
    }

    /**
     * Canto. chance: probabilidad de que un individuo cante (los machos). silenceRadius: se calla con el jugador mas cerca.
     * pause: ticks que tarda en retomar (y entre un trino y el siguiente). sing: ticks que dura un trino. rainSilence: nivel de lluvia (0 a 1) desde el que no canta.
     */
    public record Song(float chance, float silenceRadius, int pauseMin, int pauseMax, int singMin, int singMax,
                       float rainSilence) {
    }

    /**
     * Rango del nerviosismo. fleeDistance: bloques a los que huye de un jugador que se acerca o corre. hops: saltos
     * espontaneos por segundo.
     */
    public record HopperNerves(float fleeDistanceMin, float fleeDistanceMax, float hopsMin, float hopsMax) {
    }

    /** Juego de sonidos de un saltador: "cricket" o "grasshopper" (los eventos `<nombre>.jump`, `.land` y, si abre alas, `.wings`). */
    public static final java.util.Set<String> HOPPER_SOUND_SETS = java.util.Set.of("cricket", "grasshopper", "cave_cricket");

    /**
     * Planeo (opcional; null si la especie no abre alas). chance: fraccion de individuos que planean. minReach: alcance del salto
     * (bloques) desde el que abre las alas; los saltos mas cortos son brincos. gravityFactor: cuanto de la gravedad queda tras el punto
     * mas alto (0 a 1). sinkSpeed: velocidad maxima de caida planeando, en bloques por tick.
     */
    public record Glide(float chance, float minReach, float gravityFactor, float sinkSpeed) {
    }

    public record Group(float chance, int max, float radius) {
    }

    /** Peso de aparicion por bioma: gana la primera entrada que encaja; si ninguna, fallback. */
    public record BiomeWeights(List<BiomeWeight> entries, float fallback) {
        public float at(Holder<Biome> biome) {
            for (int i = 0; i < entries.size(); i++) {
                BiomeWeight entry = entries.get(i);
                if (entry.biomes().test(biome)) {
                    return entry.weight();
                }
            }
            return fallback;
        }
    }

    public record BiomeWeight(Predicate<Holder<Biome>> biomes, float weight) {
    }
}
