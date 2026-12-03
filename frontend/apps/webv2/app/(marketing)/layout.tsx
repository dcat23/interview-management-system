import { ReactNode } from 'react';
import {
  SiteHeader,
  SiteFooter,
} from '@feature/atroui-v2';

interface Props {
  children: ReactNode;
}

export default function MarketingLayout({ children }: Props) {
  return (
    <div className="flex min-h-screen flex-col">
      <SiteHeader />
      <main className="flex-1">{children}</main>
      <SiteFooter />
    </div>
  );
}
