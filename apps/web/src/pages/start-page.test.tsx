import { startPath } from './start-page'

describe('start page after login', () => {
  it.each([
    [['mop-technician'], '/dashboard'],
    [['head-of-service'], '/dashboard'],
    [['director-general'], '/dashboard'],
    [['body-fire'], '/body'],
    [['legal-admin'], '/admin/rules'],
    [['system-admin'], '/system/status'],
    [['applicant'], '/applications'],
    [[], '/'],
    [['applicant', 'mop-technician'], '/dashboard'], // the first matching role wins
  ])('%j starts at %s', (roles, path) => expect(startPath(roles)).toBe(path))
})
