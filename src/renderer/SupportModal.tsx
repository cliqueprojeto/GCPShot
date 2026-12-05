import { useEffect, useState } from 'react'
import { Check, Copy, CreditCard, ExternalLink, Heart, X } from 'lucide-react'
import appIcon from '../../build/icon.png'
import { GCP_SITE_URL, ORGANIZATION_NAME } from '../shared/branding'
import { PIX_KEY, STRIPE_DONATE_URL } from './ContributionPanel'
import qrPix from './assets/qr-pix.png'

type SupportModalProps = {
  onClose: () => void
}

export function SupportModal({ onClose }: SupportModalProps): JSX.Element {
  const [pixCopied, setPixCopied] = useState(false)
  const [stripeCopied, setStripeCopied] = useState(false)
  const [showPixCode, setShowPixCode] = useState(true)

  useEffect(() => {
    const onKey = (event: KeyboardEvent): void => {
      if (event.key === 'Escape') onClose()
    }
    window.addEventListener('keydown', onKey)
    return () => window.removeEventListener('keydown', onKey)
  }, [onClose])

  async function copyText(value: string, target: 'pix' | 'stripe'): Promise<void> {
    try {
      await navigator.clipboard.writeText(value)
    } catch {
      await window.gcpshot.copyColorText(value).catch(() => {})
    }
    if (target === 'pix') {
      setPixCopied(true)
      window.setTimeout(() => setPixCopied(false), 2200)
    } else {
      setStripeCopied(true)
      window.setTimeout(() => setStripeCopied(false), 2200)
    }
  }

  return (
    <div
      className="gcp-modal-backdrop support-modal-backdrop"
      role="dialog"
      aria-modal="true"
      aria-labelledby="support-modal-title"
      onMouseDown={(event) => {
        if (event.target === event.currentTarget) onClose()
      }}
      onKeyDown={(event) => {
        if (event.key === 'Escape') onClose()
      }}
    >
      <div className="gcp-modal support-modal">
        <header className="support-modal-head">
          <div>
            <p className="support-eyebrow">
              <Heart size={13} /> APOIE
            </p>
            <h3 id="support-modal-title">Faça parte dessa construção</h3>
            <p className="support-subtitle">
              Seu apoio mantém o aplicativo gratuito, independente e em evolução.
            </p>
          </div>
          <button type="button" className="gcp-icon-close" onClick={onClose} aria-label="Fechar apoio">
            <X size={18} />
          </button>
        </header>

        <div className="support-brand-banner">
          <img src={appIcon} alt="GCPShot" />
          <div>
            <strong>Desenvolvido por Bruno Albertini</strong>
            <a href={GCP_SITE_URL} target="_blank" rel="noreferrer">
              {ORGANIZATION_NAME} <ExternalLink size={12} />
            </a>
            <p>
              O GCPShot é gratuito e sem anúncios. Se ele ajuda no seu dia a dia, considere apoiar o desenvolvimento.
            </p>
          </div>
        </div>

        <div className="support-grid">
          <section className="support-pane">
            <span className="support-pane-tag">PIX · BRASIL</span>
            <div className="support-qr-frame">
              <img src={qrPix} alt="QR Code PIX" />
            </div>
            <p className="support-pane-hint">Escaneie com o aplicativo do seu banco.</p>
            <button type="button" className="support-pix-btn" onClick={() => void copyText(PIX_KEY, 'pix')}>
              {pixCopied ? <Check size={16} /> : <Copy size={16} />}
              {pixCopied ? 'PIX copiado!' : 'Copiar PIX'}
            </button>
            <button
              type="button"
              className="support-toggle-code"
              onClick={() => setShowPixCode((current) => !current)}
            >
              {showPixCode ? '▾ Ocultar código PIX' : '▸ Ver código PIX'}
            </button>
            {showPixCode && <code className="support-pix-code">{PIX_KEY}</code>}
          </section>

          <section className="support-pane support-pane-stripe">
            <span className="support-pane-tag">STRIPE · INTERNACIONAL</span>
            <div className="support-heart-tile" aria-hidden="true">
              <Heart size={26} />
            </div>
            <h4>Faça parte dessa construção</h4>
            <p className="support-pane-hint left">
              Contribua com qualquer valor pelo checkout seguro do Stripe.
            </p>
            <button
              type="button"
              className="support-stripe-btn"
              onClick={() => window.open(STRIPE_DONATE_URL, '_blank', 'noopener,noreferrer')}
            >
              <CreditCard size={16} />
              Contribuir via Stripe
              <ExternalLink size={14} />
            </button>
            <button
              type="button"
              className="support-copy-link"
              onClick={() => void copyText(STRIPE_DONATE_URL, 'stripe')}
            >
              {stripeCopied ? <Check size={14} /> : <Copy size={14} />}
              {stripeCopied ? 'Link do Stripe copiado!' : 'Copiar link do Stripe'}
            </button>
            <p className="support-voluntary-note">
              O apoio é voluntário. Todas as funções do aplicativo estão disponíveis sem contribuição.
            </p>
          </section>
        </div>
      </div>
    </div>
  )
}
