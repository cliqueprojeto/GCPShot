# GCPShot 0.9.2

Atualização focada em edição inteligente de elementos inseridos, captura de página inteira com rolagem e costura automática, integração nativa aprimorada no Android e correções de interface.

Desenvolvido por **Bruno Albertini · Gestão Cultural Pro**.

---

## O que mudou na 0.9.2

### 1. Edição inteligente de qualquer elemento inserido (Desktop e Android)
- **Selecionar, mover e redimensionar qualquer elemento**: após inserir retângulos, elipses, estrelas, setas (retas, curvas, Mapa Mental ou conector 90°), traços de caneta, textos, balões, carimbos, selos numerados, lupas, áreas de desfoque/pixelização ou medidas, basta clicar/tocar com a ferramenta **Selecionar / Mover** (ou dar **duplo clique / duplo toque** sobre o elemento) para selecioná-lo novamente.
- **Alças de redimensionamento e barra contextual flutuante**: elementos selecionados exibem moldura tracejada com alças clicáveis para redimensionar ou reposicionar pontas de setas (mantendo o **auto-conector magnético**!) e barra rápida com **Editar texto**, **Duplicar**, **Trazer para frente** e **Excluir** (`Delete` / `Backspace` no Desktop).
- **Edição ao vivo de propriedades**: altere cor, espessura, estilo de seta, preenchimento ou sombra com um elemento selecionado e veja a mudança instantaneamente.

### 2. Nova modalidade: Captura de Página Inteira com Rolagem + Costura Automática (Desktop e Android)
- **Captura longa perfeita**: capture sites no Chrome/navegadores, documentos longos, conversas e feeds rolando automaticamente até o final da página.
- **Costura inteligente pixel-exata**: detecta e preserva cabeçalhos fixos (barra de endereço, barra de status) uma única vez no topo e rodapés fixos uma única vez no final, alinhando cada quadro com precisão e encerrando automaticamente ao detectar o fim da rolagem.
- **Acessível no Estúdio, na Home, na Bandeja e por Tecla de Atalho**:
  - **Linux**: `Alt+5` (configurável em **Configurações → Atalhos**)
  - **Windows / macOS**: `Alt+Shift+L` / `Ctrl+Shift+L`
  - **Android**: botão **Página Inteira (Rolagem + Costura)** na Home, ícone dedicado no **Estúdio** e **duplo toque** no botão flutuante.

### 3. Android — Botão Flutuante corrigido, Captura Direta sem diálogo, Compartilhar Nativo, Gestos e Interface
- **Botão Flutuante de Acessibilidade corrigido**: registrado `AccessibilityButtonCallback` e eliminada a falha de recursão em `takeScreenshot()`, garantindo captura instantânea real ao tocar no botão flutuante do Android.
- **Captura direta e dinâmica (sem diálogo repetitivo "Compartilhar a tela")**: com o serviço de Captura Direta (Acessibilidade) ativo, a captura é disparada diretamente sem abrir o popup do sistema — inclusive ao acionar pela Home (o app recolhe automaticamente antes do print). No fallback via `MediaProjection` no Android 14+, bloqueado diretamente para a tela inteira (`createConfigForDefaultDisplay()`).
- **Aparece no Compartilhar e "Abrir com" do print nativo**: adicionados filtros `ACTION_SEND`, `ACTION_SEND_MULTIPLE`, `ACTION_EDIT` e `ACTION_VIEW` (`Editar no GCPShot`) + leitura de `clipData` do SystemUI Android 13/14/15 para enviar qualquer captura nativa ou imagem da galeria direto ao editor do GCPShot.
- **Live Color no Android com lupa de pixels 9×9**: agora é possível capturar cores diretamente da tela ou de qualquer imagem/captura usando uma lupa ampliada flutuante (posicionada acima do dedo para visibilidade total), com leitura ao vivo de **HEX / RGB / HSL**, cópia em 1 toque e envio direto para o **Color Lab** (contraste WCAG e harmonias).
- **Mais atalhos físicos, gestos multitoque e navegação rápida nas bordas**:
  - **Botões físicos**: *Volume - + Liga/Desliga*, *Volume + + Liga/Desliga*, *Volume + e Volume - juntos*, *Segurar Volume -*, *Duplo toque Volume +* e *Triplo toque Volume -*.
  - **Gestos multitoque**: *Deslizar para baixo com 2, 3 ou 4 dedos*, *Pousar 4 dedos na tela* e *Deslizar da borda lateral*, além de *Agitar (Shake)* e *Bloco Rápido*.
  - **Gestos rápidos nas bordas (Voltar / Avançar)**: deslize da borda esquerda → direita para voltar e da borda direita → esquerda para avançar/alternar telas e abas rapidamente.
- **Desfazer / Refazer estratégico + Correção do entalhe (notch)**:
  - Corrigida a colisão da barra superior do editor com o relógio, ícones de notificação e entalhe/câmera (`WindowInsets.safeDrawing`) e da barra inferior com os gestos do sistema.
  - Nova **pílula flutuante ergonômica de Desfazer / Refazer / Limpar** posicionada ao alcance do polegar logo acima da barra de ferramentas, deixando a barra superior limpa e sem cortes.

---

## Instaladores incluídos nesta versão

| Sistema | Arquivo |
| --- | --- |
| **Linux (Arch / BigLinux / Manjaro)** | `gcpshot-0.9.2-1-x86_64.pkg.tar.zst` |
| **Linux (Ubuntu / Debian / Mint)** | `GCPShot-0.9.2-Linux-amd64.deb` |
| **Linux (Fedora / openSUSE)** | `GCPShot-0.9.2-Linux-x86_64.rpm` |
| **Android (8.0+ / API 26+)** | `GCPShot-0.9.2-Android.apk` |
| **Windows (x64)** | `GCPShot-0.9.2-Windows-x64.exe` |
| **macOS (Apple Silicon M1–M4)** | `GCPShot-0.9.2-macOS-arm64.dmg` |
| **macOS (Intel x64)** | `GCPShot-0.9.2-macOS-x64.dmg` |

Quem já possui o GCPShot instalado (Desktop ou Android) recebe a notificação de atualização diretamente no aplicativo para baixar, validar (`SHA-256`) e aplicar sem precisar desinstalar.
