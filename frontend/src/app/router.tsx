import type { RouteObject } from 'react-router-dom';
import { NotFoundPage } from '../components/notFoundPage';
import { RequireAuth } from '../components/requireAuth';
import { RequireRole } from '../components/requireRole';
import { AccountPage } from '../features/account/AccountPage';
import { AdminPage } from '../features/admin/AdminPage';
import { LoginPage } from '../features/auth/LoginPage';
import { RegisterPage } from '../features/auth/RegisterPage';
import { CatalogPage } from '../features/catalog/CatalogPage';
import { HomePage } from '../features/home/HomePage';
import { InquiriesPage } from '../features/inquiries/InquiriesPage';
import { ListingDetailPage } from '../features/listing/ListingDetailPage';
import { ModerationPage } from '../features/moderation/ModerationPage';
import { OrdersPage } from '../features/orders/OrdersPage';
import { SellPage } from '../features/selling/SellPage';
import { Layout } from './layout';

export const routes: RouteObject[] = [
  {
    path: '/',
    element: <Layout />,
    children: [
      { index: true, element: <HomePage /> },
      { path: 'catalog', element: <CatalogPage /> },
      { path: 'listings/:id', element: <ListingDetailPage /> },
      { path: 'login', element: <LoginPage /> },
      { path: 'register', element: <RegisterPage /> },
      {
        path: 'sell',
        element: (
          <RequireAuth>
            <SellPage />
          </RequireAuth>
        ),
      },
      {
        path: 'account',
        element: (
          <RequireAuth>
            <AccountPage />
          </RequireAuth>
        ),
      },
      {
        path: 'orders',
        element: (
          <RequireAuth>
            <OrdersPage />
          </RequireAuth>
        ),
      },
      {
        path: 'inquiries',
        element: (
          <RequireAuth>
            <InquiriesPage />
          </RequireAuth>
        ),
      },
      {
        path: 'moderation',
        element: (
          <RequireRole roles={['MODERATOR', 'ADMIN']}>
            <ModerationPage />
          </RequireRole>
        ),
      },
      {
        path: 'admin',
        element: (
          <RequireRole roles={['ADMIN']}>
            <AdminPage />
          </RequireRole>
        ),
      },
      { path: '*', element: <NotFoundPage /> },
    ],
  },
];
