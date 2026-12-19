# GCPShot 0.9.4 · macOS Sequoia

- Ao abrir a nova versão, clique em **Autorizar** ao lado de **Gravação de tela** e confirme a permissão de gravação de tela no macOS. Se solicitado, encerre e reabra o aplicativo. A rolagem também pode exigir Acessibilidade e Automação.
- Posicione o ponteiro no monitor desejado antes de capturar. No macOS, a seleção fica restrita a esse monitor. Se a imagem vier vazia ou totalmente preta, o GCPShot tenta a ferramenta de captura do sistema. Conteúdo protegido pode continuar indisponível.
- Em novos perfis, use **Command** no macOS ou **Ctrl** no Windows com **1** para região, **2** para tela inteira, **3** para rolagem, **4** para Estúdio e **5** para Live Color. Copie e cole com Command+C/V no Mac e Ctrl+C/V no Windows. Os atalhos numéricos globais podem interferir na troca de abas de outros aplicativos. Se houver conflito, confira os atalhos atribuídos em Configurações.
- O ícone da barra de menus permite ativar ou desativar **Iniciar com o sistema**. A opção vem ativa em novos perfis. Preferências anteriores são mantidas.
- A partir desta versão, o aplicativo pode aplicar futuras atualizações em Aplicativos quando o pacote tiver hash publicado e a pasta permitir escrita. A versão 0.9.3 ainda abre o DMG para substituição manual. Não é necessário desinstalar.

Para computadores x86-64, use o DMG **x64**. Para Apple Silicon, use **arm64**. A assinatura local pode exigir nova autorização de tela após a atualização. Os pacotes de teste não são notarizados pela Apple.

## Edição e compatibilidade

- Cole imagens PNG, JPEG e WebP no Estúdio em modo de edição. Campos de texto continuam recebendo texto normalmente.
- A imagem de captura fica disponível mesmo quando chega antes da abertura do editor. O ícone do macOS foi corrigido. Ao fechar a janela para a barra de menus, o app permanece ativo sem alerta repetido.
- Se a imagem ou as ferramentas desaparecerem no macOS, encerre o aplicativo, crie o arquivo vazio `~/Library/Application Support/GCPShot/disable-gpu` e reabra. Para voltar à aceleração gráfica, renomeie o arquivo e reinicie.
- O atualizador confere tamanho e SHA-256 antes da instalação automática. No macOS, aguarda a confirmação da janela principal antes de excluir a versão anterior.
