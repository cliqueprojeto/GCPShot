import { useEffect, useRef, useState, type ReactNode } from 'react'
import {
  ArrowUpRight,
  Bell,
  Check,
  Crosshair,
  Download,
  Heart,
  Images,
  Moon,
  Palette,
  Pipette,
  Scan,
  ScanText,
  Settings2,
  Sun
} from 'lucide-react'
import appIcon from '../../build/icon.png'
import { DEVELOPER_CREDIT, GCP_SITE_URL, ORGANIZATION_NAME } from '../shared/branding'
import type { AppLanguage } from '../shared/i18n'
import { resolveLanguage } from '../shared/i18n'
import { APP_THEMES, getThemeById, type AppThemeId } from '../shared/themes'
import type { UpdateStatus } from '../shared/updates'
import './themes.css'
import './workspace.css'

export type WorkspaceView = 'home' | 'studio' | 'colors' | 'palettes'

type Props = {
  view: WorkspaceView
  version: string
  shortcut: string
  language: AppLanguage
  themeId: AppThemeId
  updateStatus: UpdateStatus | null
  onNavigate: (view: WorkspaceView) => void
  onLiveColor: () => void
  onQuickOcr: () => void
  onSettings: () => void
  onOpenSupport: () => void
  onLanguageChange: (language: AppLanguage) => void
  onThemeChange: (theme: AppThemeId) => void
  onInstallUpdate: () => void
  children: ReactNode
}

const views = [
  { view: 'home' as const, label: 'Captura', icon: Scan },
  { view: 'studio' as const, label: 'Estúdio', icon: Images },
  { view: 'colors' as const, label: 'Color Lab', icon: Pipette },
  { view: 'palettes' as const, label: 'Minhas Paletas', icon: Palette }
]

const langPills: ReadonlyArray<{ id: 'pt-BR' | 'en' | 'es'; label: string }> = [
  { id: 'pt-BR', label: 'PT' },
  { id: 'en', label: 'EN' },
  { id: 'es', label: 'ES' }
]

export function WorkspaceShell({
  view,
  version,
  shortcut,
  language,
  themeId,
  updateStatus,
  onNavigate,
  onLiveColor,
  onQuickOcr,
  onSettings,
  onOpenSupport,
  onLanguageChange,
  onThemeChange,
  onInstallUpdate,
  children
}: Props) {
  const [themeMenuOpen, setThemeMenuOpen] = useState(false)
  const themeMenuRef = useRef<HTMLDivElement>(null)
  const activeLang = resolveLanguage(language)
  const activeTheme = getThemeById(themeId)
  const hasUpdate = updateStatus?.state === 'available'
  const isUpdating = updateStatus?.state === 'downloading' || updateStatus?.state === 'installing'

  useEffect(() => {
    if (!themeMenuOpen) return
    const onPointerDown = (event: MouseEvent): void => {
      if (themeMenuRef.current && !themeMenuRef.current.contains(event.target as Node)) {
        setThemeMenuOpen(false)
      }
    }
    window.addEventListener('mousedown', onPointerDown)
    return () => window.removeEventListener('mousedown', onPointerDown)
  }, [themeMenuOpen])

  const darkThemes = APP_THEMES.filter((item) => item.mode === 'dark')
  const lightThemes = APP_THEMES.filter((item) => item.mode === 'light')

  return (
    <div className="workspace-layout">
      <aside className="workspace-sidebar">
        <button className="workspace-brand" aria-label="Início GCPShot" onClick={() => onNavigate('home')}>
          <img src={appIcon} alt="" />
          <span>
            <strong>GCPShot</strong>
            <small>Seu espaço criativo</small>
          </span>
        </button>

        <span className="workspace-label">WORKSPACE</span>
        <nav aria-label="Navegação principal">
          {views.map((item) => (
            <button
              key={item.view}
              aria-label={item.label}
              title={item.label}
              aria-current={view === item.view ? 'page' : undefined}
              onClick={() => onNavigate(item.view)}
            >
              <item.icon size={18} strokeWidth={1.85} />
              <span>{item.label}</span>
            </button>
          ))}
        </nav>

        <div className="workspace-divider" />

        <span className="workspace-label">AÇÕES RÁPIDAS</span>
        <div className="workspace-quick-actions">
          <button
            className="workspace-quick-btn"
            aria-label="Capturar texto (OCR)"
            title="Capturar texto da tela com OCR embutido"
            onClick={onQuickOcr}
          >
            <ScanText size={18} strokeWidth={1.85} />
            <span>Capturar OCR</span>
          </button>
          <button
            className="workspace-live"
            aria-label="Live Color"
            title={`Live Color (${shortcut})`}
            onClick={onLiveColor}
          >
            <Crosshair size={18} strokeWidth={1.85} />
            <span>
              Live Color
              <kbd>{shortcut}</kbd>
            </span>
          </button>
        </div>

        <div className="workspace-sidebar-footer">
          <div className="workspace-footer-actions">
            <button onClick={onSettings}>
              <Settings2 size={17} />
              <span>Configurações</span>
            </button>
            <button className="workspace-support-link" onClick={onOpenSupport}>
              <Heart size={17} />
              <span>Apoie o projeto</span>
            </button>
          </div>
          <div className="workspace-divider" />
          <div className="workspace-credit-box">
            <small className="workspace-version-tag">GCPShot {version}</small>
            <p className="workspace-developer">{DEVELOPER_CREDIT}</p>
            <a href={GCP_SITE_URL} target="_blank" rel="noreferrer" title="Acessar o site Gestão Cultural Pro">
              {ORGANIZATION_NAME}
              <ArrowUpRight size={13} />
            </a>
          </div>
        </div>
      </aside>

      <div className="workspace-main-column">
        <header className="workspace-topbar" aria-label="Barra de utilitários">
          <div className="workspace-topbar-left">
            {hasUpdate && (
              <button type="button" className="workspace-update-pill" onClick={onInstallUpdate}>
                <Download size={14} />
                <span>Atualizar para v{updateStatus?.latestVersion}</span>
              </button>
            )}
            {isUpdating && (
              <div className="workspace-update-progress-pill" role="status">
                <Download size={14} />
                <span>{updateStatus?.message || 'Atualizando…'}</span>
                <progress max={1} value={updateStatus?.progress ?? 0} />
              </div>
            )}
          </div>

          <div className="workspace-topbar-right">
            <div className="topbar-lang-switch" role="group" aria-label="Idioma rápido">
              {langPills.map((pill) => (
                <button
                  key={pill.id}
                  type="button"
                  className={activeLang === pill.id ? 'active' : ''}
                  onClick={() => onLanguageChange(pill.id)}
                  title={`Idioma ${pill.label}`}
                >
                  {pill.label}
                </button>
              ))}
            </div>

            <div className="topbar-theme-wrap" ref={themeMenuRef}>
              <button
                type="button"
                className={themeMenuOpen ? 'topbar-icon-btn active' : 'topbar-icon-btn'}
                onClick={() => setThemeMenuOpen((current) => !current)}
                title={`Tema: ${activeTheme.name}`}
                aria-label="Escolher tema da interface"
              >
                {activeTheme.mode === 'light' ? <Sun size={16} /> : <Moon size={16} />}
              </button>

              {themeMenuOpen && (
                <div className="topbar-theme-popover" role="menu" aria-label="Temas da interface">
                  <div className="topbar-theme-section">
                    <span>Temas Escuros</span>
                    {darkThemes.map((item) => (
                      <button
                        key={item.id}
                        type="button"
                        className={item.id === themeId ? 'topbar-theme-item active' : 'topbar-theme-item'}
                        onClick={() => {
                          onThemeChange(item.id)
                          setThemeMenuOpen(false)
                        }}
                      >
                        <span className="topbar-theme-dots">
                          <i style={{ background: item.swatches[0] }} />
                          <i style={{ background: item.swatches[2] }} />
                        </span>
                        <strong>{item.name}</strong>
                        {item.id === themeId && <Check size={14} />}
                      </button>
                    ))}
                  </div>
                  <div className="topbar-theme-section">
                    <span>Temas Claros</span>
                    {lightThemes.map((item) => (
                      <button
                        key={item.id}
                        type="button"
                        className={item.id === themeId ? 'topbar-theme-item active' : 'topbar-theme-item'}
                        onClick={() => {
                          onThemeChange(item.id)
                          setThemeMenuOpen(false)
                        }}
                      >
                        <span className="topbar-theme-dots">
                          <i style={{ background: item.swatches[0] }} />
                          <i style={{ background: item.swatches[2] }} />
                        </span>
                        <strong>{item.name}</strong>
                        {item.id === themeId && <Check size={14} />}
                      </button>
                    ))}
                  </div>
                </div>
              )}
            </div>

            <button
              type="button"
              className={hasUpdate ? 'topbar-icon-btn has-badge' : 'topbar-icon-btn'}
              onClick={onSettings}
              title={hasUpdate ? `Nova versão ${updateStatus?.latestVersion} disponível` : 'Atualizações e preferências'}
              aria-label="Notificações e atualizações"
            >
              <Bell size={16} />
              {hasUpdate && <i className="topbar-badge-dot" aria-hidden="true" />}
            </button>

            <button
              type="button"
              className="topbar-icon-btn heart-btn"
              onClick={onOpenSupport}
              title="Apoie o projeto (PIX / Stripe)"
              aria-label="Apoie o projeto"
            >
              <Heart size={16} />
            </button>
          </div>
        </header>

        <div className="workspace-content">{children}</div>
      </div>
    </div>
  )
}
