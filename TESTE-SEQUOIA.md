# Continuação local · Lenovo IdeaPad 3 Ryzen com macOS Sequoia

Bruno Albertini | Gestão Cultural Pro é o único crédito de desenvolvimento solicitado. Preservar a autoria e o histórico. A versão de partida é v0.9.3 (8e6bb4e), confirmada na main e na última release pública ao iniciar. A candidata 0.9.4 está em teste. Não publicar tag ou release antes de validar a máquina e corrigir falhas.

## Preparar a candidata

1. Verificar que package.json indica 0.9.4 e que há src/main/macCapture.ts e src/main/macUpdate.ts. Conferir git status e preservar arquivos locais. Conferir main e a última release novamente.
2. Confirmar macOS 15, uname -m x86_64, Node 24, npm e xcrun swiftc. Verificar aceleração Metal, resoluções e escalas com system_profiler SPDisplaysDataType. Não divulgar identificadores pessoais.
3. Na raiz, executar npm ci, npm test, npm run dist:mac e node scripts/test-macos-picker.cjs. Conferir hdiutil verify release/*macOS-x64.dmg e codesign --verify --deep --strict release/mac/GCPShot.app. Não desabilitar o Gatekeeper. Preservar a instalação anterior e testar o app instalado com consentimento do usuário.
4. Nesta sessão Linux passaram testes npm, tipos, build e abertura do Color Lab via Xvfb. Os testes de captura do CI usam imagens simuladas. Não atestam permissões, driver, teclado, GPU ou atualização no Lenovo.

## Validar e registrar resultados no Lenovo

- Ler RELEASE-NOTES-0.9.4.md. Conferir autorização, recusa, nova tentativa e reabertura. Testar Acessibilidade, Automação, câmera e microfone apenas com consentimento. Verificar o início de sessão com ícone e a opção de desativar.
- Testar as cinco combinações globais fora do app, conflito e persistência. Em perfis existentes conferir os atalhos salvos. Testar captura por menu e teclado.
- Colocar uma imagem diferente em cada monitor. Alternar ponteiro entre interno e externo, esquerda e direita, escalas distintas, desconectar e reconectar. Comparar pixels, dimensões, recorte e tela inteira. Testar rolagem, OCR, gravação e Live Color. Distinguir conteúdo protegido de falha gráfica.
- Testar atualização em cópia descartável com DMG de teste da mesma arquitetura, manifesto e hash. Confirmar aviso, download, rejeição de pacote inválido, troca, reabertura e dados preservados. O atualizador 0.9.3 não recebe a nova lógica retroativamente. Validar também o retorno à versão anterior se a abertura falhar.
- Após aprovação local, conferir artefatos e testes do workflow Build Installers para macOS x64 e arm64, Windows x64, Linux DEB, RPM e Arch, Android APK assinado. Revisar README e notas, publicar somente após validação e conferir update-manifest.json e aviso de atualização. Não incluir credenciais ou dados pessoais no repositório.
