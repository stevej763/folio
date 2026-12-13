import { compose, seed } from './stack'

/**
 * Builds and starts the e2e stack (unless E2E_REUSE=1 and it is already up), waits until the app is
 * healthy, then seeds known data.
 */
export default function globalSetup() {
  if (process.env.E2E_REUSE !== '1') {
    console.log('Starting the e2e stack (docker compose -f compose.e2e.yaml) – the first build takes a few minutes…')
    compose(['up', '-d', '--build', '--wait'])
  }
  seed()
}
