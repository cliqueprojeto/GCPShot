export type AppThemeMode = 'dark' | 'light'

export type AppThemeId =
  | 'obsidian-violet'
  | 'midnight-ocean'
  | 'emerald-noir'
  | 'amber-carbon'
  | 'alabaster-violet'
  | 'nordic-frost'
  | 'warm-sand'
  | 'sage-paper'

export type AppThemeDefinition = {
  id: AppThemeId
  name: string
  tagline: string
  mode: AppThemeMode
  windowBg: string
  swatches: [string, string, string, string]
}

export const DEFAULT_THEME_ID: AppThemeId = 'obsidian-violet'

export const APP_THEMES: readonly AppThemeDefinition[] = [
  {
    id: 'obsidian-violet',
    name: 'GCP Obsidian',
    tagline: 'Escuro assinatura com violeta luminoso',
    mode: 'dark',
    windowBg: '#0c0d14',
    swatches: ['#0c0d14', '#161826', '#6d4aff', '#a78bfa']
  },
  {
    id: 'midnight-ocean',
    name: 'Midnight Sapphire',
    tagline: 'Azul noturno profundo e ciano elétrico',
    mode: 'dark',
    windowBg: '#090f1c',
    swatches: ['#090f1c', '#121d33', '#3b82f6', '#38bdf8']
  },
  {
    id: 'emerald-noir',
    name: 'Emerald Studio',
    tagline: 'Grafite floresta com esmeralda vibrante',
    mode: 'dark',
    windowBg: '#091210',
    swatches: ['#091210', '#11211d', '#10b981', '#34d399']
  },
  {
    id: 'amber-carbon',
    name: 'Carbon Gold',
    tagline: 'Carbono fosco com ouro acetinado',
    mode: 'dark',
    windowBg: '#101014',
    swatches: ['#101014', '#1c1b22', '#f59e0b', '#fbbf24']
  },
  {
    id: 'alabaster-violet',
    name: 'Alabaster Pro',
    tagline: 'Claro cristalino com acento violeta',
    mode: 'light',
    windowBg: '#f6f7fb',
    swatches: ['#f6f7fb', '#ffffff', '#5f42eb', '#8b5cf6']
  },
  {
    id: 'nordic-frost',
    name: 'Nordic Frost',
    tagline: 'Branco gelo minimalista com safira',
    mode: 'light',
    windowBg: '#f1f5f9',
    swatches: ['#f1f5f9', '#ffffff', '#2563eb', '#0ea5e9']
  },
  {
    id: 'warm-sand',
    name: 'Atelier Sand',
    tagline: 'Papel quente editorial com âmbar',
    mode: 'light',
    windowBg: '#faf7f2',
    swatches: ['#faf7f2', '#ffffff', '#d97706', '#ea580c']
  },
  {
    id: 'sage-paper',
    name: 'Botanical Mist',
    tagline: 'Sálvia suave e verde esmeralda',
    mode: 'light',
    windowBg: '#f2f7f4',
    swatches: ['#f2f7f4', '#ffffff', '#059669', '#10b981']
  }
] as const

export function isValidThemeId(value: unknown): value is AppThemeId {
  return typeof value === 'string' && APP_THEMES.some((theme) => theme.id === value)
}

export function getThemeById(id: unknown): AppThemeDefinition {
  return APP_THEMES.find((theme) => theme.id === id) ?? APP_THEMES[0]!
}

export function applyThemeToDocument(themeId: unknown): AppThemeDefinition {
  const theme = getThemeById(themeId)
  if (typeof document !== 'undefined') {
    document.documentElement.dataset.theme = theme.id
    document.documentElement.dataset.themeMode = theme.mode
    document.documentElement.style.colorScheme = theme.mode
  }
  try {
    if (typeof localStorage !== 'undefined') {
      localStorage.setItem('gcpshot-theme', theme.id)
    }
  } catch {
    // Ignore storage failures in restricted contexts.
  }
  return theme
}
