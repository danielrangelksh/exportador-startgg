"""Ventana de escritorio del exportador (tkinter, incluido en Python).

Pensada para dejar el .exe dentro de la carpeta de Thumbnail Generator:
- lee el token que guarda la app en settings/startgg/auth-token.txt;
- ofrece los diminutivos de settings/tournaments/tournaments.json;
- guarda el lote .txt en esa carpeta por defecto.
"""
from __future__ import annotations

import json
import os
import queue
import re
import sys
import threading
import tkinter as tk
from pathlib import Path
from tkinter import filedialog, messagebox, ttk

from .api import (Cliente, ErrorExportador, Referencia, interpretar_entrada,
                  transporte_http)
from .filtros import filtrar
from .logo import ID_ESTILO, elegir_logo, preparar_logo
from .normalizador import procesar
from .resultados import guardar_csv
from .serializador import Cabecera, guardar, serializar

JUEGOS = ["ssbu", "ssbm", "ssb64r", "roa2", "sf6", "tekken8", "ggst", "ffcotw",
          "gbfvr", "2xko", "unist2"]
TODAS = "(todas)"


def carpeta_base() -> Path:
    if getattr(sys, "frozen", False):
        base = Path(sys.executable).resolve().parent
    else:
        base = Path(sys.argv[0]).resolve().parent
    # Si se ejecuta desde una subcarpeta (p. ej. exportador_src), usar la de la app.
    if not (base / "settings").exists() and (base.parent / "settings").exists():
        return base.parent
    return base


def ruta_token(base: Path) -> Path:
    return base / "settings" / "startgg" / "auth-token.txt"


def leer_token(base: Path) -> str:
    try:
        return ruta_token(base).read_text(encoding="utf-8").strip()
    except OSError:
        return os.environ.get("STARTGG_TOKEN", "")


def guardar_token(base: Path, token: str) -> None:
    ruta = ruta_token(base)
    ruta.parent.mkdir(parents=True, exist_ok=True)
    ruta.write_text(token.strip(), encoding="utf-8")


def leer_torneos_app(base: Path) -> list[tuple[str, str]]:
    """(diminutivo, nombre) de los torneos creados en Thumbnail Generator."""
    try:
        datos = json.loads((base / "settings" / "tournaments" / "tournaments.json")
                           .read_text(encoding="utf-8"))
        return [(str(t["id"]), str(t.get("name") or t["id"])) for t in datos if t.get("id")]
    except (OSError, ValueError, TypeError, KeyError):
        return []


def _ruta_preferencias(base: Path) -> Path:
    return base / "settings" / "startgg" / "exportador.json"


def leer_preferencias(base: Path) -> dict:
    try:
        return json.loads(_ruta_preferencias(base).read_text(encoding="utf-8"))
    except (OSError, ValueError):
        return {}


def guardar_preferencias(base: Path, prefs: dict) -> None:
    try:
        ruta = _ruta_preferencias(base)
        ruta.parent.mkdir(parents=True, exist_ok=True)
        ruta.write_text(json.dumps(prefs, ensure_ascii=False, indent=2), encoding="utf-8")
    except OSError:
        pass


def _simple(t: str) -> str:
    return re.sub(r"[^a-z0-9]", "", t.casefold())


def torneo_sugerido(nombre_startgg: str, torneos: list[tuple[str, str]]) -> str | None:
    """Diminutivo cuyo nombre aparece en el nombre del torneo de start.gg."""
    s = _simple(nombre_startgg)
    for dim, nombre in torneos:
        if (_simple(nombre) and _simple(nombre) in s) or (len(dim) > 2 and _simple(dim) in s):
            return dim
    return None


class Ventana:
    def __init__(self, raiz: tk.Tk, base: Path | None = None):
        self.raiz = raiz
        self.base = base or carpeta_base()
        self.cola: queue.Queue = queue.Queue()
        self.eventos: list[dict] = []
        self.resultado = None
        self.informe = None

        raiz.title("Exportador start.gg → Thumbnail Generator")
        raiz.geometry("980x680")
        raiz.minsize(760, 560)
        f = ttk.Frame(raiz, padding=10)
        f.pack(fill="both", expand=True)
        f.columnconfigure(1, weight=1)

        def fila(n, texto, widget):
            ttk.Label(f, text=texto).grid(row=n, column=0, sticky="w", pady=3, padx=(0, 8))
            widget.grid(row=n, column=1, sticky="ew", pady=3)
            return widget

        self.v_token = tk.StringVar(value=leer_token(self.base))
        fila(0, "Token de start.gg", ttk.Entry(f, textvariable=self.v_token, show="•"))

        self.v_url = tk.StringVar()
        caja = ttk.Frame(f)
        caja.columnconfigure(0, weight=1)
        ttk.Entry(caja, textvariable=self.v_url).grid(row=0, column=0, sticky="ew")
        self.b_buscar = ttk.Button(caja, text="Buscar eventos", command=self.buscar_eventos)
        self.b_buscar.grid(row=0, column=1, padx=(6, 0))
        fila(1, "URL del torneo", caja)

        self.v_evento = tk.StringVar()
        self.c_evento = fila(2, "Evento", ttk.Combobox(f, textvariable=self.v_evento, state="readonly"))

        cfg = ttk.Frame(f)
        self.prefs = leer_preferencias(self.base)
        self.torneos_app = leer_torneos_app(self.base)
        self.v_dim = tk.StringVar()
        self.v_estilo = tk.StringVar()
        etiquetas = [self._etiqueta(d, n) for d, n in self.torneos_app]
        self.c_estilo = ttk.Combobox(cfg, textvariable=self.v_estilo, values=etiquetas,
                                     width=26, state="readonly" if etiquetas else "normal")
        self.c_estilo.pack(side="left")
        self.v_estilo.trace_add("write", lambda *_: self._estilo_cambiado())
        ultimo = self.prefs.get("diminutivo")
        if ultimo and any(d == ultimo for d, _ in self.torneos_app):
            self._elegir_estilo(ultimo)
        ttk.Label(cfg, text="  Juego").pack(side="left")
        self.v_juego = tk.StringVar(value="ssbu")
        ttk.Combobox(cfg, textvariable=self.v_juego, values=JUEGOS, width=8).pack(side="left", padx=4)
        ttk.Label(cfg, text="  Arte").pack(side="left")
        self.v_arte = tk.StringVar(value="render")
        ttk.Combobox(cfg, textvariable=self.v_arte, values=["render", "mural"], width=8).pack(side="left", padx=4)
        ttk.Label(cfg, text="  Texto fecha/evento").pack(side="left")
        self.v_fecha = tk.StringVar()
        ttk.Entry(cfg, textvariable=self.v_fecha, width=20).pack(side="left", padx=4, fill="x", expand=True)
        fila(3, "Estilo (torneo de la app)", cfg)
        self.v_logo = tk.BooleanVar(value=self.prefs.get("logo_startgg", True))
        ttk.Checkbutton(f, text="Usar el logo del torneo de start.gg (marco estándar de la app "
                        "con el fondo y colores del estilo elegido)", variable=self.v_logo,
                        command=self._logo_cambiado).grid(row=5, column=1, sticky="w", pady=(0, 4))

        filt = ttk.Frame(f)
        self.v_fase = tk.StringVar(value=TODAS)
        self.c_fase = ttk.Combobox(filt, textvariable=self.v_fase, values=[TODAS], state="readonly", width=12)
        ttk.Label(filt, text="Fase").pack(side="left")
        self.c_fase.pack(side="left", padx=4)
        self.v_ronda = tk.StringVar(value=TODAS)
        self.c_ronda = ttk.Combobox(filt, textvariable=self.v_ronda, values=[TODAS], state="readonly", width=18)
        ttk.Label(filt, text="  Ronda").pack(side="left")
        self.c_ronda.pack(side="left", padx=4)
        ttk.Label(filt, text="  Jugador").pack(side="left")
        self.v_jugador = tk.StringVar()
        ttk.Entry(filt, textvariable=self.v_jugador, width=12).pack(side="left", padx=4)
        self.v_principal = tk.BooleanVar(value=False)
        ttk.Checkbutton(filt, text="Un personaje por jugador", variable=self.v_principal,
                        command=self.recalcular).pack(side="left", padx=8)
        fila(4, "Filtros", filt)
        for var in (self.v_fase, self.v_ronda, self.v_jugador, self.v_dim, self.v_juego,
                    self.v_arte, self.v_fecha):
            var.trace_add("write", lambda *_: self.actualizar_vista())

        botones = ttk.Frame(f)
        botones.grid(row=6, column=0, columnspan=2, sticky="ew", pady=(8, 4))
        self.b_obtener = ttk.Button(botones, text="Obtener sets", command=self.obtener_sets)
        self.b_obtener.pack(side="left")
        self.b_guardar = ttk.Button(botones, text="Guardar lote para thumbnails (.txt)",
                                    command=self.guardar, state="disabled")
        self.b_guardar.pack(side="left", padx=6)
        self.b_resultados = ttk.Button(botones, text="Guardar resultados (Excel)",
                                       command=self.guardar_resultados, state="disabled")
        self.b_resultados.pack(side="left")
        self.v_estado = tk.StringVar(value="Pega la URL del torneo y pulsa Buscar eventos.")
        ttk.Label(botones, textvariable=self.v_estado).pack(side="left", padx=10)

        pestañas = ttk.Notebook(f)
        pestañas.grid(row=7, column=0, columnspan=2, sticky="nsew")
        f.rowconfigure(7, weight=1)
        self.t_vista = tk.Text(pestañas, wrap="none", font=("Consolas", 10))
        self.t_informe = tk.Text(pestañas, wrap="word")
        pestañas.add(self.t_vista, text="Vista previa del archivo")
        pestañas.add(self.t_informe, text="Informe y avisos")
        for t in (self.t_vista, self.t_informe):
            t.configure(state="disabled")

        raiz.after(100, self._procesar_cola)

    # --- estilo del torneo ---------------------------------------------------
    @staticmethod
    def _etiqueta(dim: str, nombre: str) -> str:
        return f"{nombre} ({dim})" if nombre != dim else dim

    def _elegir_estilo(self, dim: str) -> None:
        for d, n in self.torneos_app:
            if d == dim:
                self.v_estilo.set(self._etiqueta(d, n))
                return

    def _estilo_cambiado(self) -> None:
        texto = self.v_estilo.get()
        dim = next((d for d, n in self.torneos_app if self._etiqueta(d, n) == texto), texto.strip())
        self.v_dim.set(dim)
        if dim:
            self.prefs["diminutivo"] = dim
            guardar_preferencias(self.base, self.prefs)

    def _logo_cambiado(self) -> None:
        self.prefs["logo_startgg"] = self.v_logo.get()
        guardar_preferencias(self.base, self.prefs)
        self.actualizar_vista()

    def _usar_logo(self) -> bool:
        return bool(self.v_logo.get() and self.resultado is not None
                    and elegir_logo(self.resultado.imagenes))

    # --- utilidades -------------------------------------------------------
    def _texto(self, widget: tk.Text, contenido: str) -> None:
        widget.configure(state="normal")
        widget.delete("1.0", "end")
        widget.insert("1.0", contenido)
        widget.configure(state="disabled")

    def _cliente(self) -> Cliente:
        token = self.v_token.get().strip()
        if not token:
            raise ErrorExportador("Falta el token de start.gg (developer.start.gg → Developer Settings).")
        return Cliente(transporte_http(token))

    def _en_hilo(self, trabajo, al_terminar) -> None:
        self.b_buscar.configure(state="disabled")
        self.b_obtener.configure(state="disabled")

        def correr():
            try:
                self.cola.put((al_terminar, trabajo(), None))
            except Exception as e:  # noqa: BLE001 - se muestra al usuario
                self.cola.put((al_terminar, None, e))
        threading.Thread(target=correr, daemon=True).start()

    def _procesar_cola(self) -> None:
        try:
            while True:
                al_terminar, valor, error = self.cola.get_nowait()
                self.b_buscar.configure(state="normal")
                self.b_obtener.configure(state="normal")
                if error is not None:
                    msg = str(error) if isinstance(error, ErrorExportador) else f"Error inesperado: {error}"
                    self.v_estado.set("Estado: fallido.")
                    messagebox.showerror("No se pudo completar", msg)
                else:
                    al_terminar(valor)
        except queue.Empty:
            pass
        self.raiz.after(100, self._procesar_cola)

    # --- acciones ---------------------------------------------------------
    def buscar_eventos(self) -> None:
        try:
            ref = interpretar_entrada(self.v_url.get())
            cliente = self._cliente()
        except ErrorExportador as e:
            messagebox.showerror("Revisa los datos", str(e))
            return
        self.v_estado.set("Consultando eventos…")
        self._en_hilo(lambda: (ref, cliente.eventos(ref)), self._eventos_listos)

    def _eventos_listos(self, valor) -> None:
        ref, (_, eventos) = valor
        try:
            guardar_token(self.base, self.v_token.get())
        except OSError:
            pass
        self.eventos = eventos
        nombres = [ev["name"] for ev in eventos]
        self.c_evento.configure(values=nombres)
        elegido = 0
        if ref.evento:
            for i, ev in enumerate(eventos):
                if ev["slug"].rsplit("/", 1)[-1] == ref.evento:
                    elegido = i
        if nombres:
            self.v_evento.set(nombres[elegido])
            self.v_estado.set(f"{len(nombres)} evento(s). Elige uno y pulsa Obtener sets.")
            if ref.evento or len(nombres) == 1:
                self.obtener_sets()
        else:
            self.v_estado.set("El torneo no tiene eventos.")

    def obtener_sets(self) -> None:
        nombre = self.v_evento.get()
        ev = next((e for e in self.eventos if e["name"] == nombre), None)
        if ev is None:
            messagebox.showinfo("Falta el evento", "Primero busca los eventos y elige uno.")
            return
        try:
            cliente = self._cliente()
        except ErrorExportador as e:
            messagebox.showerror("Revisa los datos", str(e))
            return
        self.v_estado.set("Estado: consultando sets…")
        self._en_hilo(lambda: cliente.sets_evento(ev["slug"]), self._sets_listos)

    def _sets_listos(self, res) -> None:
        if not res.completo:
            parcial = messagebox.askyesno(
                "Exportación incompleta",
                f"{res.error}\n\n¿Quieres continuar con lo recuperado? "
                "El archivo quedará INCOMPLETO.")
            if not parcial:
                self.v_estado.set("Estado: incompleto. No se exporta.")
                return
        self.resultado = res
        sugerido = torneo_sugerido(res.torneo, self.torneos_app)
        if sugerido:
            self._elegir_estilo(sugerido)
        elif not self.v_dim.get():
            messagebox.showinfo("Elige el estilo",
                                "Elige en «Estilo» el torneo de Thumbnail Generator que quieres "
                                "usar (fondo, colores y logo).")
        self.v_fecha.set(res.evento)
        self.recalcular()

    def recalcular(self) -> None:
        if self.resultado is None:
            return
        self.informe = procesar(self.resultado.sets, self.v_juego.get() or "ssbu",
                                self.v_principal.get())
        fases = sorted({e.fase for e in self.informe.todos if e.fase})
        rondas = []
        for e in self.informe.todos:
            if e.ronda and e.ronda not in rondas:
                rondas.append(e.ronda)
        self.c_fase.configure(values=[TODAS] + fases)
        self.c_ronda.configure(values=[TODAS] + rondas)
        self.actualizar_vista()

    def _filtrar(self, lista):
        fase, ronda = self.v_fase.get(), self.v_ronda.get()
        return filtrar(lista, [] if fase == TODAS else [fase], [] if ronda == TODAS else [ronda],
                       self.v_jugador.get() or None)

    def _contenido(self) -> tuple[str, int]:
        seleccion = self._filtrar(self.informe.exportados)
        dim = ID_ESTILO if self._usar_logo() else self.v_dim.get()
        cab = Cabecera(dim, self.v_fecha.get(), self.v_juego.get(), self.v_arte.get())
        return serializar(cab, seleccion), len(seleccion)

    def actualizar_vista(self) -> None:
        if self.informe is None:
            return
        contenido, n = self._contenido()
        self._texto(self.t_vista, contenido)
        inf, res = self.informe, self.resultado
        motivos: dict[str, int] = {}
        for x in inf.excluidos:
            motivos[x.motivo] = motivos.get(x.motivo, 0) + 1
        lineas = [f"Sets recuperados: {inf.recuperados} (start.gg declara {res.total_declarado})",
                  f"Duplicados eliminados: {inf.duplicados}",
                  f"Exportables: {len(inf.exportados)}; con los filtros: {n}"]
        lineas += [f"Omitidos ({m}): {c}" for m, c in sorted(motivos.items())]
        if not res.completo:
            lineas.insert(0, f"ATENCIÓN: exportación PARCIAL. {res.error}")
        if inf.advertencias:
            lineas += ["", "Avisos:"] + [f"• {a}" for a in inf.advertencias]
        self._texto(self.t_informe, "\n".join(lineas))
        if self.v_logo.get() and not elegir_logo(res.imagenes):
            lineas.insert(0, "El torneo no tiene logo en start.gg: se usa el estilo elegido tal cual.")
        estado = "listo" if res.completo else "listo (PARCIAL)"
        self.v_estado.set(f"Estado: {estado}. {n} set(s) en el archivo.")
        self.b_guardar.configure(state="normal" if n and self.v_dim.get() else "disabled")
        self.b_resultados.configure(state="normal" if self.informe.todos else "disabled")

    def guardar(self) -> None:
        contenido, _ = self._contenido()
        nombre = re.sub(r"[^\w\- ]+", "", f"lote {self.resultado.torneo} {self.resultado.evento}").strip()
        ruta = filedialog.asksaveasfilename(
            title="Guardar lote", initialdir=str(self.base), initialfile=f"{nombre}.txt",
            defaultextension=".txt", filetypes=[("Texto", "*.txt")])
        if not ruta:
            return
        aviso_logo = ""
        if self._usar_logo():
            try:
                preparar_logo(self.base, self.v_dim.get(), self.resultado.imagenes,
                              self.resultado.slug_torneo, self.resultado.torneo)
            except Exception as e:  # noqa: BLE001 - se informa al usuario
                messagebox.showerror("No se pudo preparar el logo",
                                     f"{e}\n\nDesmarca la opción del logo para usar el estilo tal cual.")
                return
            aviso_logo = ("\n\nSe creó el estilo «start.gg» con el logo del torneo. Si Thumbnail "
                          "Generator está abierto, ciérralo y ábrelo de nuevo para que lo cargue.")
        # El diálogo ya pidió confirmación si el archivo existía.
        try:
            guardar(ruta, contenido, sobrescribir=True)
        except PermissionError:
            messagebox.showerror("No se pudo guardar", "El archivo está abierto en otro programa.")
            return
        self.v_estado.set(f"Guardado: {Path(ruta).name}")
        messagebox.showinfo("Listo", "Archivo guardado.\n\nEn Thumbnail Generator usa "
                            "File → Generate thumbnails from file y elige este archivo." + aviso_logo)


def _guardar_resultados(self) -> None:
    todos = self._filtrar(self.informe.todos)
    nombre = re.sub(r"[^\w\- ]+", "", f"resultados {self.resultado.torneo} {self.resultado.evento}").strip()
    ruta = filedialog.asksaveasfilename(
        title="Guardar resultados", initialdir=str(self.base), initialfile=f"{nombre}.csv",
        defaultextension=".csv", filetypes=[("Excel (CSV)", "*.csv")])
    if not ruta:
        return
    try:
        guardar_csv(ruta, todos, sobrescribir=True)
    except PermissionError:
        messagebox.showerror("No se pudo guardar", "El archivo está abierto en otro programa (¿Excel?). Ciérralo e inténtalo de nuevo.")
        return
    self.v_estado.set(f"Guardado: {Path(ruta).name} ({len(todos)} peleas)")
    messagebox.showinfo("Listo", f"Resultados guardados: {len(todos)} peleas.")


Ventana.guardar_resultados = _guardar_resultados


def main() -> None:
    raiz = tk.Tk()
    try:
        ttk.Style().theme_use("vista")
    except tk.TclError:
        pass
    Ventana(raiz)
    raiz.mainloop()


if __name__ == "__main__":
    main()
