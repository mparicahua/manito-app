// Manito, landing. Lo que corre siempre: el enlace de descarga y el botón de la demo.
// La demo con la cámara (demo.js y MediaPipe) se carga solo cuando la persona toca el botón.

const REPO = "mparicahua/manito-app";

/** Apunta los botones de descarga al APK de la versión más nueva, aunque sea una beta (pre-release). */
async function enlazarDescarga() {
  try {
    const respuesta = await fetch(`https://api.github.com/repos/${REPO}/releases?per_page=10`, {
      headers: { Accept: "application/vnd.github+json" },
    });
    if (!respuesta.ok) return;
    const versiones = await respuesta.json();
    const version = versiones.find((v) => !v.draft && v.assets.some((a) => a.name.endsWith(".apk")));
    if (!version) return;
    const apk = version.assets.find((a) => a.name.endsWith(".apk"));
    for (const enlace of document.querySelectorAll("[data-descarga]")) enlace.href = apk.browser_download_url;
    const megas = Math.round(apk.size / 1_000_000);
    const detalle = document.getElementById("version-detalle");
    if (detalle) {
      const tipo = version.prerelease ? "beta" : "estable";
      detalle.textContent = `Versión ${version.tag_name} (${tipo}), ${megas} MB. `;
      const notas = document.createElement("a");
      notas.href = version.html_url;
      notas.textContent = "Ver qué trae";
      detalle.append(notas);
    }
  } catch {
    // Sin conexión a la API: el botón sigue llevando a la lista de versiones en GitHub.
  }
}

function prepararDemo() {
  const demo = document.getElementById("demo");
  const encender = document.getElementById("encender");
  const reintentar = document.getElementById("reintentar");
  if (!demo || !encender) return;

  if (!navigator.mediaDevices?.getUserMedia || !window.isSecureContext) {
    demo.dataset.estado = "sin";
    document.getElementById("demo-chip-texto").textContent = "Sin cámara";
    reintentar.hidden = true;
    document.getElementById("sin-texto").textContent =
      "Este navegador no deja usar la cámara aquí. Abajo ves cada gesto dibujado, y la página se usa igual sin ella.";
    return;
  }

  let modulo = null;
  const iniciar = async () => {
    try {
      modulo ??= await import("./demo.js");
      modulo.iniciar(demo);
    } catch (error) {
      console.error(error);
      demo.dataset.estado = "sin";
      document.getElementById("demo-chip-texto").textContent = "Sin conexión";
      document.getElementById("sin-titulo").textContent = "No se pudo cargar la demo";
      document.getElementById("sin-texto").textContent =
        "Revisa tu conexión e inténtalo otra vez. La página se usa igual sin ella.";
    }
  };
  encender.addEventListener("click", iniciar);
  reintentar.addEventListener("click", iniciar);
}

prepararDemo();
enlazarDescarga();
