const VISION = "https://cdn.jsdelivr.net/npm/@mediapipe/tasks-vision@1.5.0";
const MODELO =
  "https://storage.googleapis.com/mediapipe-models/gesture_recognizer/gesture_recognizer/float16/1/gesture_recognizer.task";

const CONFIG = {
  armHoldMs: 1000,
  armStillnessMax: 0.5,
  palmFacingMinWidth: 0.5,
  activationWindowMs: 10_000,
  poseScrollHoldMs: 300,
  poseScrollZoomHoldMs: 500,
  poseScrollRepeatMs: 1000,
  postureGraceMs: 300,
  pauseHoldMs: 1000,
  smoothingAlpha: 0.5,
  minGestureScore: 0.6,
  okMaxAperture: 0.3,
  thumbMinLength: 0.45,
  thumbMaxAngleDegrees: 40,
  thumbClearance: 0.2,
  thumbFistMax: 0,
  apagarSinManoMs: 60_000,
};
const MIN_LADO = 0.6;

const P = { MUNECA: 0, PULGAR_MCP: 2, PULGAR_IP: 3, PULGAR: 4, INDICE_MCP: 5, INDICE_PIP: 6, INDICE: 8,
  MEDIO_MCP: 9, MEDIO_PIP: 10, MEDIO: 12, ANULAR_MCP: 13, ANULAR_PIP: 14, ANULAR: 16, MENIQUE_MCP: 17,
  MENIQUE_PIP: 18, MENIQUE: 20 };
const DEDOS = {
  pulgar: [P.PULGAR, P.PULGAR_IP],
  indice: [P.INDICE, P.INDICE_PIP],
  medio: [P.MEDIO, P.MEDIO_PIP],
  anular: [P.ANULAR, P.ANULAR_PIP],
  menique: [P.MENIQUE, P.MENIQUE_PIP],
};
const HUESOS = [[0, 1, 2, 3, 4], [5, 6, 7, 8], [9, 10, 11, 12], [13, 14, 15, 16], [17, 18, 19, 20], [0, 5, 9, 13, 17, 0]];
const PALMA = [P.MUNECA, P.INDICE_MCP, P.MEDIO_MCP, P.ANULAR_MCP, P.MENIQUE_MCP];
const SIN_PULGAR = [P.MUNECA, ...Array.from({ length: 16 }, (_, i) => i + P.INDICE_MCP)];
const ENLATADOS = {
  Open_Palm: "abierta", Closed_Fist: "puno", Pointing_Up: "indice", Thumb_Up: "pulgarArriba",
  Thumb_Down: "pulgarAbajo", Victory: "paz", ILoveYou: "tequiero",
};

const distancia = (a, b) => Math.hypot(a.x - b.x, a.y - b.y);
const iguales = (a, b) => a.length === b.length && a.every((x) => b.includes(x));

function postura(mano, gesto) {
  const tam = Math.max(distancia(mano[P.MUNECA], mano[P.MEDIO_MCP]), 1e-4);
  const muneca = mano[P.MUNECA];
  const extendidos = Object.entries(DEDOS)
    .filter(([, [punta, art]]) => distancia(muneca, mano[punta]) > distancia(muneca, mano[art]))
    .map(([dedo]) => dedo);
  const largos = extendidos.filter((d) => d !== "pulgar");
  const pinza = distancia(mano[P.PULGAR], mano[P.INDICE]) / tam;
  if (pinza <= CONFIG.okMaxAperture && ["medio", "anular", "menique"].every((d) => extendidos.includes(d))) return "ok";
  const enlatado = gesto && gesto.categoryName !== "None" && gesto.score >= CONFIG.minGestureScore ? gesto : null;
  const abiertaSegura = enlatado?.categoryName === "Open_Palm" && extendidos.includes("pulgar");
  if (iguales(largos, ["indice", "medio", "anular"]) && !abiertaSegura) return "tres";
  if (largos.length === 0 && extendidos.includes("pulgar")) {
    const pulgar = direccionPulgar(mano, tam);
    if (pulgar) return pulgar;
  }
  if (enlatado) {
    const esPulgar = enlatado.categoryName === "Thumb_Up" || enlatado.categoryName === "Thumb_Down";
    if (!esPulgar || largos.length > 0) return ENLATADOS[enlatado.categoryName] ?? "otra";
    const alcance = alcancePulgar(mano, tam, enlatado.categoryName === "Thumb_Up");
    if (alcance === "fuera") return ENLATADOS[enlatado.categoryName];
    if (alcance === "medio") return "duda";
  }
  if (extendidos.length >= 4) return "abierta";
  if (largos.length === 0) return "puno";
  if (iguales(largos, ["indice"])) return "indice";
  if (iguales(largos, ["indice", "medio"])) return "paz";
  if (iguales(largos, ["indice", "menique"])) return "tequiero";
  return "otra";
}

function direccionPulgar(mano, tam) {
  const base = mano[P.PULGAR_MCP];
  const punta = mano[P.PULGAR];
  const dx = punta.x - base.x;
  const dy = punta.y - base.y;
  if (Math.hypot(dx, dy) / tam < CONFIG.thumbMinLength) return null;
  const grados = (Math.atan2(Math.abs(dx), Math.abs(dy)) * 180) / Math.PI;
  if (grados > CONFIG.thumbMaxAngleDegrees) return null;
  const arriba = dy < 0;
  const alcance = alcancePulgar(mano, tam, arriba);
  if (alcance === "fuera") return arriba ? "pulgarArriba" : "pulgarAbajo";
  if (alcance === "medio") return "duda";
  return null;
}

function alcancePulgar(mano, tam, arriba) {
  const punta = mano[P.PULGAR].y;
  const otros = SIN_PULGAR.map((i) => mano[i].y);
  const sale = (arriba ? Math.min(...otros) - punta : punta - Math.max(...otros)) / tam;
  if (sale >= CONFIG.thumbClearance) return "fuera";
  if (sale > CONFIG.thumbFistMax) return "medio";
  return "dentro";
}

class Motor {
  constructor() {
    this.armada = false;
    this.ultimaActividad = 0;
    this.quietaDesde = null;
    this.centro = null;
    this.tiempo = null;
    this.velocidad = { x: 0, y: 0 };
    this.scroll = null;
    this.punoDesde = null;
  }

  reiniciarMano() {
    this.quietaDesde = null;
    this.centro = null;
    this.scroll = null;
    this.punoDesde = null;
  }

  procesar(mano, gesto, t, zoom = { activo: false }) {
    const salida = { pose: null, avance: 0, mover: null, evento: null, zoom: zoom.activo };
    if (this.armada && t - this.ultimaActividad >= CONFIG.activationWindowMs) {
      this.armada = false;
      salida.evento = "desarmada";
    }
    if (!mano) {
      this.reiniciarMano();
      return salida;
    }
    const pose = postura(mano, gesto);
    salida.pose = pose;
    const tam = Math.max(distancia(mano[P.MUNECA], mano[P.MEDIO_MCP]), 1e-4);
    this.medirVelocidad(mano, tam, t);

    if (!this.armada) {
      const anchoPalma = distancia(mano[P.INDICE_MCP], mano[P.MENIQUE_MCP]) / tam;
      const quieta = Math.hypot(this.velocidad.x, this.velocidad.y) < CONFIG.armStillnessMax;
      if (pose === "abierta" && quieta && anchoPalma >= CONFIG.palmFacingMinWidth) {
        this.quietaDesde ??= t;
        salida.avance = Math.min(1, (t - this.quietaDesde) / CONFIG.armHoldMs);
        if (t - this.quietaDesde >= CONFIG.armHoldMs) {
          this.armada = true;
          this.ultimaActividad = t;
          this.quietaDesde = null;
          this.scroll = null;
          this.punoDesde = null;
          salida.evento = "armada";
        }
      } else {
        this.quietaDesde = null;
      }
      return salida;
    }

    if (pose === "puno") {
      this.scroll = null;
      this.punoDesde ??= t;
      salida.avance = Math.min(1, (t - this.punoDesde) / CONFIG.pauseHoldMs);
      if (t - this.punoDesde >= CONFIG.pauseHoldMs) {
        this.armada = false;
        this.punoDesde = null;
        salida.evento = "detenida";
      }
      return salida;
    }
    this.punoDesde = null;

    const dir = pose === "indice" && !zoom.activo ? "arriba" : pose === "paz" ? "abajo" : null;
    if (!dir) {
      if (this.scroll) {
        this.scroll.perdidaDesde ??= t;
        if (t - this.scroll.perdidaDesde > CONFIG.postureGraceMs) this.scroll = null;
      }
      return salida;
    }
    if (!this.scroll || this.scroll.dir !== dir) {
      const espera = dir === "arriba" ? CONFIG.poseScrollZoomHoldMs : CONFIG.poseScrollHoldMs;
      this.scroll = { dir, siguiente: t + espera, perdidaDesde: null, pasos: 0 };
      return salida;
    }
    this.scroll.perdidaDesde = null;
    if (t >= this.scroll.siguiente) {
      this.scroll.siguiente = t + CONFIG.poseScrollRepeatMs;
      this.scroll.pasos += 1;
      this.ultimaActividad = t;
      salida.mover = dir;
    }
    return salida;
  }

  medirVelocidad(mano, tam, t) {
    const centro = {
      x: PALMA.reduce((s, i) => s + mano[i].x, 0) / PALMA.length,
      y: PALMA.reduce((s, i) => s + mano[i].y, 0) / PALMA.length,
    };
    if (this.centro && this.tiempo !== null && t > this.tiempo) {
      const seg = (t - this.tiempo) / 1000;
      const a = CONFIG.smoothingAlpha;
      this.velocidad = {
        x: a * ((centro.x - this.centro.x) / seg / tam) + (1 - a) * this.velocidad.x,
        y: a * ((centro.y - this.centro.y) / seg / tam) + (1 - a) * this.velocidad.y,
      };
    } else {
      this.velocidad = { x: 0, y: 0 };
    }
    this.centro = centro;
    this.tiempo = t;
  }

  segundosArmada(t) {
    return this.armada ? Math.max(0, Math.ceil((this.ultimaActividad + CONFIG.activationWindowMs - t) / 1000)) : 0;
  }
}

const LECTURAS = {
  abierta: ["Mano abierta", "Quieta 1 s para armar"],
  indice: ["Scroll arriba", "Índice arriba"],
  paz: ["Scroll abajo", "Paz: índice y medio"],
  puno: ["Puño", "Sostén 1 s para detener"],
  pulgarArriba: ["Pulgar arriba", "En la app: Inicio"],
  pulgarAbajo: ["Pulgar abajo", "En la app: Volver"],
  tequiero: ["Te quiero", "En la app: el cursor"],
  tres: ["Tres dedos", "En la app: el volumen"],
  ok: ["OK", "En la app: la captura"],
  duda: ["No estoy seguro", "¿Puño o pulgar? Sé más claro"],
};

let reconocedor = null;
let sesion = null;

async function crearReconocedor() {
  if (reconocedor) return reconocedor;
  const vision = await import(`${VISION}/vision_bundle.mjs`);
  const archivos = await vision.FilesetResolver.forVisionTasks(`${VISION}/wasm`);
  const opciones = (delegate) => ({
    baseOptions: { modelAssetPath: MODELO, delegate },
    runningMode: "VIDEO",
    numHands: 2,
  });
  try {
    reconocedor = await vision.GestureRecognizer.createFromOptions(archivos, opciones("GPU"));
  } catch {
    reconocedor = await vision.GestureRecognizer.createFromOptions(archivos, opciones("CPU"));
  }
  return reconocedor;
}

export async function iniciar(demo) {
  if (sesion) return;
  const ui = elementos(demo);
  ui.pieApagada.textContent = "Solo se enciende si tocas el botón.";
  ponerEstado(ui, "cargando", "Cargando");
  let flujo;
  try {
    [flujo] = await Promise.all([
      navigator.mediaDevices.getUserMedia({
        video: { facingMode: "user", width: { ideal: 640 }, height: { ideal: 480 } },
        audio: false,
      }),
      crearReconocedor(),
    ]);
  } catch (error) {
    flujo?.getTracks().forEach((pista) => pista.stop());
    mostrarError(ui, error);
    return;
  }
  ui.video.srcObject = flujo;
  await ui.video.play();
  sesion = { flujo, motor: new Motor(), ui, ultimoTiempoVideo: -1, ultimaMano: performance.now(), cuadro: 0 };
  ui.apagar.hidden = false;
  ui.flotante.hidden = false;
  ponerEstado(ui, "mirando", "Mirando");
  ui.apagar.onclick = () => apagar();
  document.addEventListener("visibilitychange", alOcultar);
  bucle();
}

function alOcultar() {
  if (document.hidden) apagar();
}

export function apagar(motivo) {
  if (!sesion) return;
  const { flujo, ui, cuadro } = sesion;
  cancelAnimationFrame(cuadro);
  flujo.getTracks().forEach((pista) => pista.stop());
  ui.video.srcObject = null;
  document.removeEventListener("visibilitychange", alOcultar);
  sesion = null;
  ui.apagar.hidden = true;
  ui.flotante.hidden = true;
  ui.contexto.clearRect(0, 0, ui.lienzo.width, ui.lienzo.height);
  for (const el of [ui.guia, ui.armada, ui.lecturaGesto, ui.lecturaDetalle]) el.textContent = "";
  if (motivo) ui.pieApagada.textContent = motivo;
  ponerEstado(ui, "apagada", "Cámara apagada");
}

function bucle() {
  if (!sesion) return;
  const { ui, motor } = sesion;
  const ahora = performance.now();
  if (ui.video.readyState >= 2 && ui.video.currentTime !== sesion.ultimoTiempoVideo) {
    sesion.ultimoTiempoVideo = ui.video.currentTime;
    const resultado = reconocedor.recognizeForVideo(ui.video, ahora);
    const manos = resultado.landmarks ?? [];
    const elegida = elegirMano(resultado);
    const mano = elegida === null ? null : manos[elegida];
    const gesto = elegida === null ? null : resultado.gestures?.[elegida]?.[0] ?? null;
    const otras = manos.filter((_, i) => i !== elegida);
    if (mano) sesion.ultimaMano = ahora;
    const salida = motor.procesar(mano, gesto, ahora, revisarZoom(resultado, ahora));
    if (salida.mover) moverPagina(salida.mover);
    dibujar(ui, mano, otras, motor, salida);
    pintar(ui, motor, salida, Boolean(mano), ahora);
    if (ahora - sesion.ultimaMano > CONFIG.apagarSinManoMs) {
      apagar("Se apagó sola porque no vio tu mano en un minuto.");
      return;
    }
  }
  sesion.cuadro = requestAnimationFrame(bucle);
}

function elegirMano(resultado) {
  const manos = resultado.landmarks ?? [];
  if (manos.length === 0) {
    sesion.lado = null;
    return null;
  }
  const lado = (i) => resultado.handedness?.[i]?.[0];
  let elegida = 0;
  if (sesion.lado) {
    const misma = manos.findIndex((_, i) => lado(i)?.categoryName === sesion.lado && lado(i).score >= MIN_LADO);
    if (misma >= 0) elegida = misma;
    return elegida;
  }
  sesion.lado = lado(0)?.categoryName ?? null;
  return elegida;
}

function revisarZoom(resultado, t) {
  const manos = resultado.landmarks ?? [];
  const indices = manos.filter((m, i) => postura(m, resultado.gestures?.[i]?.[0] ?? null) === "indice").length;
  if (indices >= 2) {
    sesion.zoomDesde ??= t;
    sesion.zoomPerdidoDesde = null;
  } else if (sesion.zoomDesde !== null && sesion.zoomDesde !== undefined) {
    sesion.zoomPerdidoDesde ??= t;
    if (manos.length === 0 || t - sesion.zoomPerdidoDesde > CONFIG.postureGraceMs) {
      sesion.zoomDesde = null;
      sesion.zoomPerdidoDesde = null;
    }
  }
  return { activo: sesion.zoomDesde !== null && sesion.zoomDesde !== undefined };
}

function moverPagina(dir) {
  const suave = !window.matchMedia("(prefers-reduced-motion: reduce)").matches;
  const paso = Math.round(window.innerHeight * 0.6);
  window.scrollBy({ top: dir === "abajo" ? paso : -paso, behavior: suave ? "smooth" : "auto" });
}

function pintar(ui, motor, salida, hayMano, t) {
  const pose = salida.pose;
  const moviendo = motor.armada && motor.scroll && motor.scroll.pasos > 0 && (pose === "indice" || pose === "paz");
  if (salida.evento === "detenida") sesion.detenida = true;
  if (salida.evento === "armada") sesion.detenida = false;

  if (motor.armada) {
    const texto = moviendo ? (motor.scroll.dir === "abajo" ? "Bajando" : "Subiendo") : "Armada";
    ponerEstado(ui, moviendo ? "moviendo" : "armada", texto);
  } else if (sesion.detenida) {
    ponerEstado(ui, "detenida", "Detenida");
  } else {
    ponerEstado(ui, "mirando", "Mirando");
  }
  ui.demo.dataset.mano = hayMano ? "si" : "no";

  ui.armada.textContent = motor.armada ? `Armada · ${motor.segundosArmada(t)} s` : "";
  if (!hayMano) {
    ui.guia.textContent = sesion.detenida
      ? "Detenida. Abre la mano 1 segundo para seguir."
      : "Muestra la mano abierta, quieta 1 segundo";
  } else if (!motor.armada) {
    ui.guia.textContent = pose === "abierta" ? "Quieta un segundo…" : "Abre la mano y déjala quieta 1 segundo";
  } else {
    ui.guia.textContent = "Índice arriba para subir, paz para bajar";
  }
  let lectura = salida.zoom ? ["Zoom", "Disponible en la app"] : pose ? LECTURAS[pose] : null;
  if (lectura && !salida.zoom && !motor.armada && (pose === "indice" || pose === "paz" || pose === "puno")) {
    lectura = [lectura[0], "Primero arma con la mano abierta"];
  }
  ui.lecturaGesto.textContent = lectura?.[0] ?? "";
  ui.lecturaDetalle.textContent = lectura?.[1] ?? "";

  const esfera = ui.esfera;
  esfera.dataset.modo = motor.armada ? "armada" : sesion.detenida ? "detenida" : "mirando";
  let avance = salida.avance;
  if (motor.armada && !(pose === "puno")) {
    avance = Math.max(0, (motor.ultimaActividad + CONFIG.activationWindowMs - t) / CONFIG.activationWindowMs);
  }
  esfera.style.setProperty("--avance", avance.toFixed(3));
  const icono = moviendo ? (motor.scroll.dir === "abajo" ? "#i-abajo" : "#i-arriba")
    : pose === "puno" && motor.armada ? "#i-pausa" : sesion.detenida ? "#i-pausa" : "#i-logo";
  if (ui.icono.getAttribute("href") !== icono) ui.icono.setAttribute("href", icono);
  ui.cartel.textContent = moviendo ? (motor.scroll.dir === "abajo" ? "Bajando" : "Subiendo")
    : motor.armada ? (pose === "puno" ? "Deteniendo…" : "Armada")
    : sesion.detenida ? "Detenida" : hayMano ? "" : "Abre la mano 1 s";
}

function dibujar(ui, mano, otras, motor, salida) {
  const { lienzo, contexto, video } = ui;
  const escala = window.devicePixelRatio || 1;
  const ancho = lienzo.clientWidth;
  const alto = lienzo.clientHeight;
  if (lienzo.width !== Math.round(ancho * escala) || lienzo.height !== Math.round(alto * escala)) {
    lienzo.width = Math.round(ancho * escala);
    lienzo.height = Math.round(alto * escala);
  }
  contexto.setTransform(escala, 0, 0, escala, 0, 0);
  contexto.clearRect(0, 0, ancho, alto);
  if (!mano && otras.length === 0) return;

  const proporcion = (video.videoWidth || 4) / (video.videoHeight || 3);
  let w = ancho;
  let h = ancho / proporcion;
  if (h > alto) {
    h = alto;
    w = alto * proporcion;
  }
  const x0 = (ancho - w) / 2;
  const y0 = (alto - h) / 2;
  const punto = (p) => [x0 + (1 - p.x) * w, y0 + p.y * h];
  const grosor = Math.max(2.5, Math.min(w, h) / 120);
  contexto.lineCap = "round";
  contexto.lineJoin = "round";

  const estilo = getComputedStyle(ui.demo);
  contexto.globalAlpha = 0.6;
  for (const otra of otras) trazar(contexto, otra, punto, grosor, estilo.getPropertyValue("--turquesa-claro"), estilo.getPropertyValue("--texto-2"));
  contexto.globalAlpha = 1;
  if (!mano) return;
  const deteniendo = motor.armada && salida.pose === "puno";
  const hueso = deteniendo ? estilo.getPropertyValue("--ambar") : motor.armada ? estilo.getPropertyValue("--turquesa") : "#5a6272";
  const relleno = motor.armada ? estilo.getPropertyValue("--texto") : "#9aa3b2";
  trazar(contexto, mano, punto, grosor, hueso, relleno);
}

function trazar(contexto, mano, punto, grosor, hueso, relleno) {
  contexto.strokeStyle = hueso;
  contexto.lineWidth = grosor;
  for (const cadena of HUESOS) {
    contexto.beginPath();
    cadena.forEach((i, n) => {
      const [x, y] = punto(mano[i]);
      if (n === 0) contexto.moveTo(x, y);
      else contexto.lineTo(x, y);
    });
    contexto.stroke();
  }
  contexto.fillStyle = relleno;
  for (const p of mano) {
    const [x, y] = punto(p);
    contexto.beginPath();
    contexto.arc(x, y, grosor * 1.45, 0, Math.PI * 2);
    contexto.fill();
  }
}

function ponerEstado(ui, estado, texto) {
  if (ui.demo.dataset.estado !== estado) ui.demo.dataset.estado = estado;
  if (ui.chip.textContent !== texto) ui.chip.textContent = texto;
}

function mostrarError(ui, error) {
  const nombre = error?.name ?? "";
  let titulo = "La demo necesita la cámara";
  let texto = "Está bien. Abajo ves cada gesto dibujado, y la página se usa igual sin ella.";
  let chip = "Sin cámara";
  if (nombre === "NotAllowedError" || nombre === "SecurityError") {
    titulo = "No diste permiso para la cámara";
    texto = "Si cambias de idea, permítela en el candado junto a la dirección y toca Intentar otra vez. La página se usa igual sin ella.";
    chip = "Sin permiso";
  } else if (nombre === "NotFoundError" || nombre === "OverconstrainedError") {
    titulo = "No encontramos una cámara";
    texto = "Conecta una o abre la página en tu celular. Abajo ves cada gesto dibujado.";
  } else if (nombre === "NotReadableError") {
    titulo = "Otra app está usando la cámara";
    texto = "Ciérrala y toca Intentar otra vez.";
  } else if (!nombre || nombre === "TypeError") {
    titulo = "No se pudo cargar la demo";
    texto = "Revisa tu conexión e inténtalo otra vez. La página se usa igual sin ella.";
    chip = "Sin conexión";
  }
  ui.sinTitulo.textContent = titulo;
  ui.sinTexto.textContent = texto;
  ponerEstado(ui, "sin", chip);
}

function elementos(demo) {
  const $ = (id) => document.getElementById(id);
  const lienzo = $("lienzo");
  return {
    demo,
    lienzo,
    contexto: lienzo.getContext("2d"),
    video: $("video"),
    chip: $("demo-chip-texto"),
    guia: $("guia"),
    armada: $("armada"),
    lecturaGesto: $("lectura-gesto"),
    lecturaDetalle: $("lectura-detalle"),
    apagar: $("apagar"),
    sinTitulo: $("sin-titulo"),
    sinTexto: $("sin-texto"),
    pieApagada: demo.querySelector(".capa--apagada .capa__pie"),
    flotante: $("flotante"),
    esfera: $("flotante-esfera"),
    icono: $("flotante-ico").querySelector("use"),
    cartel: $("flotante-cartel"),
  };
}
export { postura, Motor };
