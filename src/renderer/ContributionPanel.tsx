import { useState } from 'react'
import { Check, Copy, CreditCard, ExternalLink, Heart } from 'lucide-react'
import type { AppLanguage } from '../shared/i18n'
import { t } from '../shared/i18n'
import qrPix from './assets/qr-pix.png'

export { GCP_SITE_URL } from '../shared/branding'
export const PIX_KEY =
  '00020126850014br.gov.bcb.pix0136e474b71b-7491-4eac-992f-632652e5a4eb0223DEV GESTAO CULTURAL PRO5204000053039865802BR5915BRUNO ALBERTINI6006BRASIL62200516ChromeExtensions63042B27'
export const STRIPE_DONATE_URL = 'https://donate.stripe.com/fZu4gzeBSfhbd7451F6Ri00'

type ContributionPanelProps = {
  language: AppLanguage
}

export function ContributionPanel({ language }: ContributionPanelProps): JSX.Element {
  const [copied, setCopied] = useState(false)
  const [stripeCopied, setStripeCopied] = useState(false)

  async function copyPixKey(): Promise<void> {
    try {
      await navigator.clipboard.writeText(PIX_KEY)
    } catch {
      await window.gcpshot.copyColorText(PIX_KEY).catch(() => {})
    }
    setCopied(true)
    window.setTimeout(() => setCopied(false), 2200)
  }

  async function copyStripeLink(): Promise<void> {
    try {
      await navigator.clipboard.writeText(STRIPE_DONATE_URL)
    } catch {
      await window.gcpshot.copyColorText(STRIPE_DONATE_URL).catch(() => {})
    }
    setStripeCopied(true)
    window.setTimeout(() => setStripeCopied(false), 2200)
  }

  return (
    <aside className="contribution-card" aria-label={t(language, 'contributeTitle')}>
      <div className="contribution-card-head">
        <div>
          <span className="support-eyebrow">
            <Heart size={13} /> APOIE
          </span>
          <h3>Faça parte dessa construção</h3>
          <p className="contribution-lead">{t(language, 'contributeLead')} {t(language, 'contributeNote')}</p>
        </div>
      </div>

      <div className="support-grid compact">
        <section className="support-pane">
          <span className="support-pane-tag">PIX · BRASIL</span>
          <div className="support-qr-frame compact">
            <img src={qrPix} alt={t(language, 'contributePixScan')} />
          </div>
          <p className="support-pane-hint">{t(language, 'contributePixScan')}</p>
          <button type="button" className="support-pix-btn" onClick={() => void copyPixKey()} title={t(language, 'contributeCopy')}>
            {copied ? <Check size={15} /> : <Copy size={15} />}
            {copied ? t(language, 'contributeCopied') : 'Copiar PIX'}
          </button>
          <input className="support-pix-input" readOnly value={PIX_KEY} aria-label={t(language, 'contributePixKey')} />
        </section>

        <section className="support-pane support-pane-stripe">
          <span className="support-pane-tag">STRIPE · INTERNACIONAL</span>
          <div className="support-heart-tile" aria-hidden="true">
            <Heart size={24} />
          </div>
          <h4>{t(language, 'contributeStripeTitle')}</h4>
          <p className="support-pane-hint left">{t(language, 'contributeStripeHint')}</p>
          <button
            type="button"
            className="support-stripe-btn"
            onClick={() => window.open(STRIPE_DONATE_URL, '_blank', 'noopener,noreferrer')}
          >
            <CreditCard size={15} />
            {t(language, 'contributeStripeButton')}
            <ExternalLink size={14} />
          </button>
          <button type="button" className="support-copy-link" onClick={() => void copyStripeLink()}>
            {stripeCopied ? <Check size={14} /> : <Copy size={14} />}
            {stripeCopied ? 'Link do Stripe copiado!' : 'Copiar link do Stripe'}
          </button>
          <p className="support-voluntary-note">{t(language, 'contributeFooter')}</p>
        </section>
      </div>
    </aside>
  )
}
