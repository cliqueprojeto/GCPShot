!macro customWelcomePage
  !define MUI_WELCOMEPAGE_TITLE "Bem-vindo ao GCPShot"
  !define MUI_WELCOMEPAGE_TEXT "Capture. Extraia. Crie. Compartilhe.$\r$\n$\r$\nCapturas com setas curvas, conectores para mapas mentais, OCR offline embutido, PDF pesquisavel, Estudio de Imagem redesenhado e 8 temas claros e escuros.$\r$\n$\r$\nClique em Avancar para instalar."
  !insertmacro MUI_PAGE_WELCOME
!macroend

!macro customInstall
  CreateShortCut "$INSTDIR\Desinstalar GCPShot.lnk" "$INSTDIR\${UNINSTALL_FILENAME}" "" "$INSTDIR\${UNINSTALL_FILENAME}" 0 "" "" "Desinstalar GCPShot"
!macroend
