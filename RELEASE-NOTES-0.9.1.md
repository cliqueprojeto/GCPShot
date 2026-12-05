# GCPShot 0.9.1

Atualização de polimento e novos recursos criativos para o **GCPShot** — **Desktop (Linux Arch/BigLinux, Debian/Ubuntu, Fedora, Windows, macOS)** e **Android nativo**.

Desenvolvido por **Bruno Albertini · Gestão Cultural Pro**.

---

## O que mudou na 0.9.1

### 1. Sub-barras e menus contextuais que nunca atrapalham o print
- **Fechamento automático ao clicar fora**: ao escolher estilo, forma, cor, espessura ou medida e clicar sobre o print para começar a desenhar, a sub-barra de opções e os popovers **recolhem automaticamente**.
- **Atalho `Esc` em etapas**: pressionar `Esc` fecha primeiro qualquer sub-barra, popover ou caixa de texto aberta (mantendo sua captura intacta); pressionar `Esc` novamente cancela a captura.
- Botão `×` discreto no canto direito da sub-barra para recolher com 1 clique quando preferir.

### 2. Setas curvas, Mapa Mental e conectores automáticos magnéticos
- **Novos estilos exclusivos de setas (9 opções)**:
  - **GCP Pro** (ponta cônica em alto contraste com contorno branco e sombra)
  - **Curva** (arco quadrático suave com botão **Inverter arco**)
  - **Mapa Mental** (curva S cúbica orgânica com tangentes suaves)
  - **Conector** (rota ortogonal em 90° com cantos arredondados para fluxogramas)
  - **Clássica**, **Stealth**, **Bloco**, **Dupla** e **Aberta**
- **Auto-conectar magnético (Mapas Mentais com prints)**: ao aproximar uma seta de qualquer Retângulo, Elipse, Estrela, Texto, Balão, Selo Numerado ou Carimbo, surgem **pontos magnéticos nas bordas** para encaixe preciso — e, ao mover uma forma conectada, **as setas ligadas a ela acompanham automaticamente**!
- **Controle de espessura completo (`1px` a `24px`)**: presets rápidos + slider fino integrados diretamente dentro da sub-barra de opções para todas as ferramentas de desenho, formas e setas (Desktop e Android).
- **Paletas estratégicas exclusivas GCP**: *Destaque*, *GCP*, *Mapa Mental*, *Editorial* e *Neon*, além de acesso instantâneo às suas **Minhas Paletas**.

### 3. Linux / BigLinux / Arch — atualização imediata do novo ícone no menu
- Novo hook de instalação/atualização (`gcpshot.install`) no pacote **Arch / BigLinux** (`gcpshot-0.9.1-1-x86_64.pkg.tar.zst`) atualizando automaticamente `gtk-update-icon-cache`, `update-desktop-database` e `/usr/share/pixmaps/gcpshot.png`.
- Limpeza automática do cache de ícones do KDE Plasma (`icon-cache.kcache` + `kbuildsycoca`) na primeira abertura após atualizar, garantindo que o novo ícone apareça imediatamente em **Aplicativos → Gráficos**.

### 4. Android — assinatura oficial de release (v1 + v2 + v3) e paridade completa
- **`GCPShot-0.9.1-Android.apk`** agora assinado com **certificado oficial permanente de release** (`Bruno Albertini · Gestão Cultural Pro`, esquemas **v1, v2 e v3**, build `release` não-depurável), eliminando o bloqueio por certificado de depuração e garantindo atualizações futuras diretas in-place sem desinstalar.
- Atualizador interno do Android atualizado para validar `SHA-256` diretamente no formato de array do `update-manifest.json`.
- Editor móvel atualizado com **setas Curva, Mapa Mental e Conector**, **auto-conexão magnética**, **slider fino de espessura (`2dp–18dp`)** e recolhimento automático das subopções ao tocar para desenhar.

---

## Instaladores incluídos nesta versão

| Sistema | Arquivo |
| --- | --- |
| **Linux (Arch / BigLinux / Manjaro)** | `gcpshot-0.9.1-1-x86_64.pkg.tar.zst` |
| **Linux (Ubuntu / Debian / Mint)** | `GCPShot-0.9.1-Linux-amd64.deb` |
| **Linux (Fedora / openSUSE)** | `GCPShot-0.9.1-Linux-x86_64.rpm` |
| **Android (8.0+ / API 26+)** | `GCPShot-0.9.1-Android.apk` |
| **Windows (x64)** | `GCPShot-0.9.1-Windows-x64.exe` |
| **macOS (Apple Silicon M1–M4)** | `GCPShot-0.9.1-macOS-arm64.dmg` |
| **macOS (Intel x64)** | `GCPShot-0.9.1-macOS-x64.dmg` |

Quem já possui o GCPShot instalado recebe a notificação de atualização diretamente no aplicativo para baixar, validar (`SHA-256`) e aplicar automaticamente.
