import { redirect } from 'next/navigation';

// The reviewer view has one page until proposal review arrives.
export default function ReviewerPage() {
  redirect('/reviewer/questions');
}
