# GCPShot 0.9.3

Atualização focada na captura de Página Inteira com costura perfeita, no botão flutuante personalizável do Android, em capturas sempre limpas e na assinatura verificada do APK.

Desenvolvido por **Bruno Albertini · Gestão Cultural Pro**.

---

## O que mudou na 0.9.3

### 1. Página Inteira (Rolagem + Costura) refeita — emenda perfeita (Android e Desktop)
- **Alinhamento exato ao pixel**: cada tela é comparada com a anterior em resolução vertical total e sobre **toda a área em comum**, não mais por uma faixa pequena em escala reduzida. Acabaram os desvios de 1 a 3 pixels que geravam "degraus" e linhas repetidas.
- **Emenda invisível**: a junção é feita na linha em que as duas telas são idênticas (normalmente o espaço entre duas linhas de texto), longe de sombras, barras de rolagem e botões flutuantes.
- **Cabeçalhos e rodapés fixos uma única vez**: barra de status, barra de endereço, menus fixos e abas inferiores aparecem só no topo e no fim da imagem.
- **Listas com itens parecidos** (cards, feeds, conversas) ficam alinhadas usando a distância real da rolagem para desempatar.
- **Sem "chute"**: se duas telas não puderem ser alinhadas com segurança, a captura termina ali, com tudo o que já estava correto, em vez de colar um pedaço repetido.
- **Android — rolagem controlada**: o arraste automático agora para o dedo antes de soltar, sem inércia. A página anda exatamente o necessário e nenhum trecho é pulado entre uma tela e outra.
- **Android — menos memória**: as telas são recortadas assim que a emenda é conhecida, permitindo páginas mais longas (até 20 telas) sem travar.

### 2. Android — Botão flutuante personalizável, com expandir e recolher
- **Tamanho** (36 a 76 dp), **6 cores** (Violeta GCP, Grafite, Claro, Oceano, Esmeralda e Rosa) e **opacidade em uso**.
- **Transparência em repouso**: o botão fica translúcido depois de alguns segundos sem uso (Nunca, 2, 3, 5 ou 10 s) e volta ao normal ao tocar.
- **Recolher na borda**: o botão se esconde pela metade na lateral depois de um tempo sem uso (4 s a 1 min) ou ao ser arrastado até a borda; um toque expande de volta.
- **Menu expansível**: segure o botão para abrir **Capturar · Página inteira · OCR · Live Color · Recolher · Fechar** (ou escolha "Segurar = OCR", como antes).
- **Encaixe lateral opcional** e posição lembrada entre reinícios e ao girar a tela.
- Tudo em **Ajustes → Atalhos de botões e gestos → Personalizar botão flutuante**, com prévia ao vivo.

### 3. Android — Capturas sem nenhum elemento da interface
- O botão flutuante, o menu, a alça lateral e as faixas de gesto são **retirados da tela antes de cada captura** e só voltam depois que a imagem foi tirada, inclusive quando o Android pede nova tentativa ou quando a captura usa a permissão de compartilhamento de tela.
- O painel de **Configurações Rápidas é fechado** antes do print disparado pelo bloco rápido.
- Ao capturar a partir do app, o GCPShot espera a animação de saída terminar antes do print.
- Nenhum aviso aparece na tela durante a captura de página inteira.

### 4. Android — Assinatura verificada e menos alertas do Play Protect
- **Verificação automática a cada versão**: o APK só é publicado depois de conferidos a assinatura `v2 + v3` (`apksigner`), o **certificado oficial** (SHA-256 `D8:3D:68:FA:7F:4E:DB:68:EE:EF:80:85:88:4F:45:91:60:07:6E:E0:9F:F6:E0:36:03:04:AE:02:8F:FD:A8:34`), o alinhamento de 16 KB e a ausência de modo de depuração. Um APK sem a assinatura oficial nunca é gerado como release.
- **Privilégio mínimo na Acessibilidade**: o serviço não recebe eventos de outros apps, não lê o conteúdo das janelas e só pede os botões de volume quando um atalho físico está escolhido. Antes de ativar, o app explica com clareza o que é e o que não é feito.
- Removida a permissão de inicialização automática com o sistema.
- A impressão digital da assinatura aparece em **Ajustes → Atualizações** para conferência.

### 5. Atualizações com notificação, direto por cima
- **Verificação em segundo plano** (a cada 12 h, só com internet) e **notificação** com o botão **Atualizar agora**.
- Antes de instalar, o app confere o `SHA-256`, se o arquivo é mesmo o GCPShot, se a versão é mais nova e se o **certificado de assinatura é o mesmo** do app instalado.
- A instalação usa o instalador de pacotes do Android: basta confirmar **Atualizar**, sem desinstalar e sem perder capturas e configurações.
- Opção **Avisar quando houver nova versão** em **Ajustes → Atualizações**.

### 6. Correções
- Configurações alteradas no app passam a valer na hora para o botão flutuante e para os atalhos físicos, sem reiniciar serviços.
- A captura pela permissão de compartilhamento de tela usa o tamanho real da tela (com barra de status e de navegação).

---

## Instaladores incluídos nesta versão

| Sistema | Arquivo |
| --- | --- |
| **Linux (Arch / BigLinux / Manjaro)** | `gcpshot-0.9.3-1-x86_64.pkg.tar.zst` |
| **Linux (Ubuntu / Debian / Mint)** | `GCPShot-0.9.3-Linux-amd64.deb` |
| **Linux (Fedora / openSUSE)** | `GCPShot-0.9.3-Linux-x86_64.rpm` |
| **Android (8.0+ / API 26+)** | `GCPShot-0.9.3-Android.apk` |
| **Windows (x64)** | `GCPShot-0.9.3-Windows-x64.exe` |
| **macOS (Apple Silicon M1–M4)** | `GCPShot-0.9.3-macOS-arm64.dmg` |
| **macOS (Intel x64)** | `GCPShot-0.9.3-macOS-x64.dmg` |

Quem já possui o GCPShot instalado (Desktop ou Android) recebe a notificação de atualização diretamente no aplicativo para baixar, validar (`SHA-256` e, no Android, o certificado de assinatura) e aplicar sem precisar desinstalar.
