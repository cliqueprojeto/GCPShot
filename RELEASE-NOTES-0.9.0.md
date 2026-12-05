# GCPShot 0.9.0

Nova geração do **GCPShot** — interface renovada, captura com setas estilo GCP Pro, **OCR offline embutido com cópia automática e escaneamento visual**, **exportação em PDF pesquisável**, **Estúdio de Imagem redesenhado**, **8 temas claros e escuros**, **novo ícone oficial em todos os sistemas** e o lançamento do **aplicativo nativo para Android** com atualizações diretas pelo GitHub.

Desenvolvido por **Bruno Albertini · Gestão Cultural Pro**.

---

## Principais novidades

### 1. Nova identidade visual e 8 temas claros e escuros
- **Novo ícone oficial premium** recriado em alta definição para Windows (`.ico`), macOS (`.dmg`), Linux (ícones `hicolor` e bandeja) e Android (ícone adaptativo).
- **8 temas selecionáveis** na nova aba **Configurações → Aparência** e pelo seletor rápido na barra superior:
  - **Escuros**: *GCP Obsidian*, *Midnight Sapphire*, *Emerald Studio*, *Carbon Gold*.
  - **Claros**: *Alabaster Pro*, *Nordic Frost*, *Atelier Sand*, *Botanical Mist*.
- **Interface Workspace elevada**: barra superior utilitária (`PT / EN / ES`, seletor rápido de temas, sino de atualizações com progresso em tempo real e botão **♡ Apoie o projeto**), grade Bento de ações rápidas e navegação refinada.

### 2. Anotações estilo GCP Pro e subopções contextuais aprimoradas
- **Setas estilo GCP Pro** com ponta cônica, contorno branco de destaque e sombra projetada, além de 6 estilos rápidos (*GCP Pro*, *Clássica*, *Stealth*, *Bloco*, *Dupla*, *Aberta*), traços sólidos/tracejados/pontilhados e controle visual de sombra e borda.
- **Painel contextual de subopções** para Caneta + Marca-texto, preenchimento de formas (*Contorno*, *Translúcido*, *Sólido*), cantos arredondados, fundo de texto (*Livre*, *Pílula*, *Cartão*), selos numerados automáticos (`#1, #2, #3…`) e seletor de cores com acesso direto às **Minhas Paletas**.
- **Captura em Tela Inteira redesenhada**: sem bordas de recorte artificial — barra superior limpa com dimensões exatas, troca rápida de monitor e botão **Recortar região**.

### 3. OCR offline embutido + PDF pesquisável
- **100% embutido e offline** (nenhuma imagem sai do seu computador ou celular), priorizando automaticamente o idioma da interface (`Português + Inglês`, `English`, `Español + English`).
- **Efeito visual de escaneamento a laser em tela** durante a leitura do texto.
- **Cópia automática para a área de transferência** assim que o OCR conclui, pronto para colar imediatamente em qualquer aplicativo.
- **Exportação em PDF pesquisável (com OCR)** tanto na captura quanto no Estúdio de Imagem — mantendo a captura visualmente idêntica, mas com camada invisível de texto selecionável e pesquisável.

### 4. Estúdio de Imagem redesenhado
- Layout unificado em 3 colunas (biblioteca de capturas, palco central com zoom/comparar Antes e Depois e inspetor lateral temático) com abas rápidas (*Editar imagem*, *Criar colagem*, *Camadas*).
- Nova ferramenta **Moldura / Beautify** (gradientes, margem, cantos arredondados, sombra e barra estilo janela), **12 filtros**, redimensionamento, pincéis com seta GCP Pro e mosaico, cópia direta, OCR e exportação em **PDF (OCR)**.

### 5. Lançamento do GCPShot nativo para Android (`GCPShot-0.9.0-Android.apk`)
- Aplicativo totalmente nativo em **Kotlin + Jetpack Compose + Material 3** com integração direta ao sistema Android:
  - **Botão flutuante** sobre outros apps (toque = capturar e anotar; segurar = capturar com OCR automático).
  - **Bloco nas Configurações Rápidas** (Quick Settings Tile) para captura em 1 toque.
  - **Atalhos personalizáveis de botões físicos e gestos** via Acessibilidade (*Volume+ e Volume- juntos*, *Segurar Volume-*, *Duplo toque em Volume+* e *Agitar o celular*) com captura direta sem prompts repetitivos no Android 11+.
  - **Interceptação automática de capturas padrão do sistema**, abrindo prints nativos direto no editor do GCPShot.
  - **Editor de desenho otimizado para o dedo** com traços suavizados por curvas Bézier, setas estilo GCP Pro, marca-texto, formas, numeração, ocultação por mosaico, OCR offline (ML Kit embarcado) com feixe visual de escaneamento + cópia automática e exportação em **PDF pesquisável**.
  - **Estúdio móvel**, **Color Lab & Paletas**, os **8 temas claros e escuros** e o modal **♡ Apoie o projeto (PIX + Stripe)**.
  - **Atualizações diretas pelo GitHub dentro do app** com verificação SHA-256 e instalação in-place sem precisar desinstalar.

### 6. Apoie o projeto (PIX + Stripe Internacional)
- Novo botão de coração **♡** na barra superior e no menu lateral (Desktop e Android) abrindo o modal contextual com **QR Code PIX**, cópia em 1 clique e checkout internacional via **Stripe**.

---

## Instaladores incluídos nesta versão

| Sistema | Arquivo |
| --- | --- |
| **Windows (x64)** | `GCPShot-0.9.0-Windows-x64.exe` |
| **macOS (Apple Silicon M1–M4)** | `GCPShot-0.9.0-macOS-arm64.dmg` |
| **macOS (Intel x64)** | `GCPShot-0.9.0-macOS-x64.dmg` |
| **Linux (Ubuntu / Debian / Mint)** | `GCPShot-0.9.0-Linux-amd64.deb` |
| **Linux (Fedora / openSUSE)** | `GCPShot-0.9.0-Linux-x86_64.rpm` |
| **Linux (BigLinux / Manjaro / Arch)** | `gcpshot-0.9.0-1-x86_64.pkg.tar.zst` |
| **Android (8.0+ / API 26+)** | `GCPShot-0.9.0-Android.apk` |

Quem já possui o GCPShot instalado receberá a notificação de atualização diretamente no aplicativo para baixar, validar (`SHA-256`) e aplicar automaticamente.
