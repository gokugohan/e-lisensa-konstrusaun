import { Component, type ErrorInfo, type ReactNode } from 'react'
import { useTranslation } from 'react-i18next'
import { Button } from '@/components/ui/button'
import { Card, CardDescription, CardFooter, CardHeader, CardTitle } from '@/components/ui/card'

function CrashMessage() {
  const { t } = useTranslation()
  return (
    <Card className="mx-auto max-w-md border-destructive" role="alert">
      <CardHeader>
        <CardTitle>{t('err.crash.title')}</CardTitle>
        <CardDescription>{t('err.crash.body')}</CardDescription>
      </CardHeader>
      <CardFooter>
        <Button onClick={() => window.location.reload()}>{t('err.crash.reload')}</Button>
      </CardFooter>
    </Card>
  )
}

/**
 * Keeps a crash in one screen from blanking the whole app: the header and menu stay, the screen shows a translated
 * message. Nothing about the error (it may hold case data) is shown or sent anywhere (privacy, rule 6).
 * Give it a `key` that changes on navigation so another page starts clean.
 */
export class ErrorBoundary extends Component<{ children: ReactNode }, { failed: boolean }> {
  state = { failed: false }

  static getDerivedStateFromError() {
    return { failed: true }
  }

  componentDidCatch(_error: Error, _info: ErrorInfo) {
    // Deliberately not logged: browser logs are not ours to collect, and the message may carry personal data.
  }

  render() {
    return this.state.failed ? <CrashMessage /> : this.props.children
  }
}
