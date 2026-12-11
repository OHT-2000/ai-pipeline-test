import { Link } from 'react-router-dom';
import { PageShell } from '../../components/pageShell';

export function RegisterPage() {
  return (
    <PageShell
      title="Create an account"
      description="Registration is delivered by FEAT-003. This page reserves the route and layout."
    >
      <p>
        Already registered? <Link to="/login">Log in</Link>
      </p>
    </PageShell>
  );
}
