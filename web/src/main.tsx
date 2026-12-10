import { StrictMode } from 'react'
import { createRoot } from 'react-dom/client'
import './index.css'
import SmartPrintApp from './SmartPrintApp.tsx'

createRoot(document.getElementById('root')!).render(
  <StrictMode>
    <SmartPrintApp />
  </StrictMode>,
)
