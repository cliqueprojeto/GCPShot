import React from 'react'
import ReactDOM from 'react-dom/client'
import { applyThemeToDocument, DEFAULT_THEME_ID } from '../shared/themes'
import { App } from './App'
import './themes.css'
import './styles.css'

try {
  applyThemeToDocument(localStorage.getItem('gcpshot-theme') ?? DEFAULT_THEME_ID)
} catch {
  applyThemeToDocument(DEFAULT_THEME_ID)
}

ReactDOM.createRoot(document.getElementById('root')!).render(
  <React.StrictMode>
    <App />
  </React.StrictMode>
)
