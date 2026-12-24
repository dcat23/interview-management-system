// Client-safe entry: components, hooks, stores and constants.
// Server-only code goes in server.ts.

// constants / lib
export * from './lib/constants/metadata';
export * from './lib/project-brief';

// hooks
export * from './hooks/ui/use-controlled-state';

// stores
export * from './stores/clients-filter-store';
export * from './stores/processes-filter-store';
export * from './stores/sessions-filter-store';

// ui primitives
export * from './components/ui/common/action-table';
export * from './components/ui/common/avatar';
export * from './components/ui/common/badge';
export * from './components/ui/common/button';
export * from './components/ui/common/calender';
export * from './components/ui/common/card';
export * from './components/ui/common/checkbox';
export * from './components/ui/common/command';
export * from './components/ui/common/dialog';
export * from './components/ui/common/drawer';
export * from './components/ui/common/dropdown-menu';
export * from './components/ui/common/input-group';
export * from './components/ui/common/input';
export * from './components/ui/common/kbd';
export * from './components/ui/common/label';
export * from './components/ui/common/popover';
export * from './components/ui/common/progress';
export * from './components/ui/common/select';
export * from './components/ui/common/separator';
export * from './components/ui/common/skeleton';
export * from './components/ui/common/sortable-list';
export * from './components/ui/common/stat-tile';
export * from './components/ui/common/table';
export * from './components/ui/common/tabs';
export * from './components/ui/common/textarea';
export * from './components/ui/common/tooltip';
export * from './components/ui/common/truncated-cell';
export * from './components/ui/v-table-5';
export {
  CopyButton,
  buttonVariants as copyButtonVariants,
  type CopyButtonProps,
} from './components/ui/animate-ui/components/buttons/copy';
export * from './components/ui/animate-ui/primitives/animate/slot';
export {
  Button as AnimateButton,
  type ButtonProps as AnimateButtonProps,
} from './components/ui/animate-ui/primitives/buttons/button';

// app
export * from './components/app/app-header';

// auth
export * from './components/auth/login-button';
export * from './components/auth/login-form';

// blocks
export * from './components/blocks/command-menu';
export * from './components/blocks/contact-form';
export * from './components/blocks/feature-grid';
export * from './components/blocks/hero';
export * from './components/blocks/project-planner';
export * from './components/blocks/resources-content';
export * from './components/blocks/resume';
export * from './components/blocks/site-footer';
export * from './components/blocks/site-header';

// admin
export * from './components/admin/user-form-dialog';
export * from './components/admin/user-role-badge';
export * from './components/admin/users-table';
export * from './components/admin/client-name-modes-table';

// marketer
export * from './components/marketer/awaiting-decision';
export * from './components/marketer/client-lookup-field';
export * from './components/marketer/marketer-header';
export * from './components/marketer/marketer-kpis';
export * from './components/marketer/marketer-process-view';
export * from './components/marketer/marketer-sessions-table';
export * from './components/marketer/new-process-button';
export * from './components/marketer/new-process-drawer';
export * from './components/marketer/process-created-toast';
export * from './components/marketer/recent-processes';
export * from './components/marketer/schedule-session-drawer';
export * from './components/marketer/session-feedback-view';
export * from './components/marketer/session-status-control';
export * from './components/marketer/stalled-processes';
export * from './components/marketer/supporter-select';
export * from './components/marketer/upcoming-sessions';
export * from './components/marketer/user-lookup-field';
export * from './components/marketer/value-autocomplete-field';
export { SessionDetailDrawer as MarketerSessionDetailDrawer } from './components/marketer/session-detail-drawer';
export { SessionQuestionsDialog as MarketerSessionQuestionsDialog } from './components/marketer/session-questions-dialog';

// supporter
export * from './components/supporter/api-key-settings';
export * from './components/supporter/oauth-client-settings';
export * from './components/supporter/connected-app-settings';
export * from './components/oauth/oauth-consent';
export * from './components/oauth/oauth-notice';
export * from './components/supporter/client-active-processes';
export * from './components/supporter/clients-table';
export * from './components/supporter/processes-table';
export * from './components/supporter/process-resume';
export * from './components/supporter/process-status-badge';
export * from './components/supporter/profile-settings';
export * from './components/supporter/question-detail-dialog';
export * from './components/supporter/questions-browser';
export * from './components/supporter/propose-question-form';
export * from './components/supporter/bulk-propose-form';
export * from './components/reviewer/proposal-review-list';
export * from './components/supporter/session-feedback';
export * from './components/supporter/sessions-table';
export * from './components/supporter/session-status-badge';
export * from './components/supporter/settings-fields';
export * from './components/supporter/settings-panel';
export * from './components/supporter/todays-sessions';
export {
  SessionDetailDrawer as SupporterSessionDetailDrawer,
  type SessionDrawerRenderProps,
} from './components/supporter/session-detail-drawer';
export { SessionQuestionsDialog as SupporterSessionQuestionsDialog } from './components/supporter/session-questions-dialog';

// top-level
export * from './components/command-menu-02';
export * from './components/schedule-import-drawer';
export { default as ScheduleImport } from './components/schedule-import';
