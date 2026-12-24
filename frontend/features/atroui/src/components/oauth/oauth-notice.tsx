import Link from 'next/link';
import type { ReactNode } from 'react';
import { buttonVariants } from '../ui/common/button';
import { Card, CardContent, CardDescription, CardHeader, CardTitle } from '../ui/common/card';

interface Props {
  title: string;
  children: ReactNode;
  /** A way out, e.g. back to the user's home. */
  action?: { href: string; label: string };
}

/** A message on the MCP connector sign-in pages: an expired link, a role that can't connect. */
export function OAuthNotice({ title, children, action }: Props) {
  return (
    <Card>
      <CardHeader className="text-center">
        <CardTitle className="text-xl">{title}</CardTitle>
        <CardDescription>{children}</CardDescription>
      </CardHeader>
      {action ? (
        <CardContent className="flex justify-center">
          <Link href={action.href} className={buttonVariants({ variant: 'outline' })}>
            {action.label}
          </Link>
        </CardContent>
      ) : null}
    </Card>
  );
}
