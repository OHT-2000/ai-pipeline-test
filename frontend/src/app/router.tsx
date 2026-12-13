import type { RouteObject } from 'react-router-dom';
import { NotFoundPage } from '../components/notFoundPage';
import { RequireAuth } from '../components/requireAuth';
import { RequireRole } from '../components/requireRole';
import { ProfilePage } from '../features/account/ProfilePage';
import { UserListPage } from '../features/admin-users/UserListPage';
import { BannerAdminPage } from '../features/banners/BannerAdminPage';
import { AuditLogPage } from '../features/admin-metrics/AuditLogPage';
import { MetricsDashboardPage } from '../features/admin-metrics/MetricsDashboardPage';
import { LoginPage } from '../features/auth/LoginPage';
import { ForgotPasswordPage } from '../features/auth/ForgotPasswordPage';
import { RegisterPage } from '../features/auth/RegisterPage';
import { ResetPasswordPage } from '../features/auth/ResetPasswordPage';
import { CatalogPage } from '../features/catalog/CatalogPage';
import { HomePage } from '../features/home/HomePage';
import { InquiriesPage } from '../features/inquiries/InquiriesPage';
import { InquiryThreadPage } from '../features/inquiries/InquiryThreadPage';
import { ListingDetailPage } from '../features/listing/ListingDetailPage';
import { ModerationPage } from '../features/moderation/ModerationPage';
import { OrderDetailPage } from '../features/orders/OrderDetailPage';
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
      { path: 'forgot-password', element: <ForgotPasswordPage /> },
      { path: 'reset-password', element: <ResetPasswordPage /> },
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
            <ProfilePage />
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
        path: 'orders/:id',
        element: (
          <RequireAuth>
            <OrderDetailPage />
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
        path: 'inquiries/:id',
        element: (
          <RequireAuth>
            <InquiryThreadPage />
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
            <UserListPage />
          </RequireRole>
        ),
      },
      {
        path: 'admin/banners',
        element: (
          <RequireRole roles={['ADMIN']}>
            <BannerAdminPage />
          </RequireRole>
        ),
      },
      {
        path: 'admin/metrics',
        element: (
          <RequireRole roles={['ADMIN']}>
            <MetricsDashboardPage />
          </RequireRole>
        ),
      },
      {
        path: 'admin/audit',
        element: (
          <RequireRole roles={['ADMIN']}>
            <AuditLogPage />
          </RequireRole>
        ),
      },
      { path: '*', element: <NotFoundPage /> },
    ],
  },
];
