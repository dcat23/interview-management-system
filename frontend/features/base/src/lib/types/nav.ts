import type { Role } from "./user";
import type { IconName } from "lucide-react/dynamic"

/**
 * [nav-item]
 * next-feature@0.1.4-0
 * July 25th 2026, 3:09:14 am
 */
export interface NavItem {
    name: string
    href: string
    icon: IconName
}

export const DASHBOARD: NavItem = { 
    name: 'Home', href: '/dashboard', icon: 'layout-dashboard' 
}
export const QUESTIONS: NavItem = { 
    name: 'Questions', href: '/questions', icon: 'book-open' 
}
export const PROCESSES: NavItem = { 
    name: 'Processes', href: '/processes', icon: 'briefcase'
}
export const SESSIONS: NavItem = { 
    name: 'Sessions', href: '/sessions', icon: 'calendar-check' 
}
export const SETTINGS: NavItem = { 
    name: 'Settings', href: '/settings', icon: 'settings' 
}

// Role-scoped apps (atro-ui) nest every page under /<role>, so settings lives
// at /<role>/settings rather than the flat /settings the dashboard uses.
export function settingsNav(role: Role): NavItem {
    return { ...SETTINGS, href: `/${role}/settings` }
}
/**
 * [role-nav-items]
 * next-feature@0.1.4-0
 * July 25th 2026, 3:10:39 am
 */
const supporter: NavItem[] = [
    { name: 'Sessions', href: '/supporter/sessions', icon: 'calendar-check' },
    { name: 'Processes', href: '/supporter/processes', icon: 'briefcase' },
    { name: 'Clients', href: '/supporter/clients', icon: 'building-2' },
    { name: 'Questions', href: '/supporter/questions', icon: 'book-open' },
    settingsNav('supporter'),
] as const;

export const ROLE_NAV: Record<Role, NavItem[]> = {
    candidate: [
        { name: 'My Processes', href: '/candidate/processes', icon: 'briefcase' },
    ],
    // New processes are created from the dashboard header drawer, not a route.
    marketer: [
        { name: 'Sessions', href: '/marketer/sessions', icon: 'calendar-check' },
        { name: 'Processes', href: '/marketer/processes', icon: 'briefcase' },
        { name: 'Clients', href: '/marketer/clients', icon: 'building-2' },
        settingsNav('marketer'),
    ],
    supporter,
    reviewer: [
        { name: 'Proposals', href: '/reviewer/proposals', icon: 'inbox' },
        { name: 'Questions', href: '/reviewer/questions', icon: 'book-open' },
    ],
    admin: [
        { name: 'Users', href: '/admin/users', icon: 'users' },
        { name: 'Processes', href: '/admin/processes', icon: 'briefcase' },
        { name: 'Question Bank', href: '/admin/questions', icon: 'book-open' },
        { name: 'Clients', href: '/admin/clients', icon: 'building-2' },
    ],
} as const;

export const COMMON_NAV: NavItem[] =[
    DASHBOARD,
    SESSIONS,
    PROCESSES,
    QUESTIONS,
]

export const AVAILABLE_NAV: NavItem[] =[
    DASHBOARD,
    SESSIONS,
    PROCESSES
]


export const SECONDARY_NAV: NavItem[] =[
    SETTINGS
]
