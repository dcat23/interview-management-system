import type { UserRole } from '@feature/base/server';
import { Badge } from '../ui/common/badge';

export const ROLE_LABEL: Record<UserRole, string> = {
  CANDIDATE: 'Candidate',
  MARKETER: 'Marketer',
  SUPPORTER: 'Supporter',
  ADMIN: 'Admin',
  REVIEWER: 'Reviewer',
};

interface Props {
  role: UserRole;
}

export function UserRoleBadge({ role }: Props) {
  return (
    <Badge variant={role === 'ADMIN' ? 'default' : 'outline'} className="text-[10px]">
      {ROLE_LABEL[role]}
    </Badge>
  );
}

/** One badge per role, in the backend's order. */
export function UserRoleBadges({ roles }: { roles: UserRole[] }) {
  return (
    <span className="inline-flex flex-wrap gap-1">
      {roles.map((role) => (
        <UserRoleBadge key={role} role={role} />
      ))}
    </span>
  );
}

export default UserRoleBadge;
