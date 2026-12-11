import { Link } from 'react-router-dom';
import { useSession } from '../app/providers';
import { hasRole, isStaff } from '../lib/session';

export function Header() {
  const { session, signOut } = useSession();

  return (
    <header className="site-header">
      <a className="skip-link" href="#main">
        Skip to main content
      </a>
      <div className="site-header__bar">
        <Link className="brand" to="/">
          Marketplace
        </Link>
        <nav aria-label="Primary">
          <ul className="nav-list">
            <li>
              <Link to="/catalog">Browse</Link>
            </li>
            {session ? (
              <>
                <li>
                  <Link to="/sell">Sell</Link>
                </li>
                <li>
                  <Link to="/orders">Orders</Link>
                </li>
                <li>
                  <Link to="/inquiries">Inquiries</Link>
                </li>
                {isStaff(session) ? (
                  <li>
                    <Link to="/moderation">Moderation</Link>
                  </li>
                ) : null}
                {hasRole(session, 'ADMIN') ? (
                  <li>
                    <Link to="/admin">Administration</Link>
                  </li>
                ) : null}
                <li>
                  <Link to="/account">{session.user.displayName}</Link>
                </li>
                <li>
                  <button type="button" className="link-button" onClick={signOut}>
                    Log out
                  </button>
                </li>
              </>
            ) : (
              <>
                <li>
                  <Link to="/login">Log in</Link>
                </li>
                <li>
                  <Link to="/register">Register</Link>
                </li>
              </>
            )}
          </ul>
        </nav>
      </div>
    </header>
  );
}
