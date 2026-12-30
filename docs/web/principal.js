const REPO = "mparicahua/manito-app";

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
      modulo ??= await import("./demo.js?v=3");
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
