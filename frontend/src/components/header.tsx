import { useState } from 'react';
import { Link, useNavigate } from 'react-router-dom';
import { useSession } from '../app/providers';
import { hasRole, isStaff } from '../lib/session';

export function Header() {
  const { session, signOut } = useSession();
  const navigate = useNavigate();
  const [query, setQuery] = useState('');

  return (
    <header className="site-header">
      <a className="skip-link" href="#main">
        Skip to main content
      </a>
      <div className="site-header__bar">
        <Link className="brand" to="/">
          Marketplace
        </Link>

        <form
          className="header-search"
          role="search"
          onSubmit={(event) => {
            event.preventDefault();
            const trimmed = query.trim();
            navigate(trimmed ? `/catalog?query=${encodeURIComponent(trimmed)}` : '/catalog');
          }}
        >
          <label htmlFor="site-search" className="skip-link">
            Find listings
          </label>
          <input
            id="site-search"
            type="search"
            placeholder="Search cameras, watches, furniture…"
            value={query}
            onChange={(event) => setQuery(event.target.value)}
          />
          <button type="submit">Find</button>
        </form>

        <nav aria-label="Primary">
          <ul className="nav-list">
            <li>
              <Link to="/catalog">Browse</Link>
            </li>
            {session ? (
              <>
                <li>
                  <Link to="/sell" className="nav-cta">
                    Sell
                  </Link>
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
                  <>
                    <li>
                      <Link to="/admin">Administration</Link>
                    </li>
                    <li>
                      <Link to="/admin/banners">Banners</Link>
                    </li>
                    <li>
                      <Link to="/admin/metrics">Metrics</Link>
                    </li>
                    <li>
                      <Link to="/admin/audit">Audit log</Link>
                    </li>
                  </>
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
                  <Link to="/register" className="nav-cta">
                    Register
                  </Link>
                </li>
              </>
            )}
          </ul>
        </nav>
      </div>
    </header>
  );
}
