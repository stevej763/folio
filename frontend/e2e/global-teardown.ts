import { compose } from './stack'

/** Stops the stack and deletes its database, unless E2E_KEEP=1 (handy for re-running with E2E_REUSE=1). */
export default function globalTeardown() {
  if (process.env.E2E_KEEP !== '1') {
    compose(['down', '-v'])
  }
}
