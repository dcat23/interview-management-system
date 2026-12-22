/**
 * Matches ClientResponse on the backend (client/dto/ClientResponse.java).
 */
/**
 * How a client's name is treated when it appears in a proposed question. BLOCK (the default)
 * refuses the draft; WARN, for names that are also common words or technologies, lets it through
 * and shows the hit to the reviewer. Admins set it.
 */
export type NameMatchMode = 'BLOCK' | 'WARN';

export interface Client {
  id: string;
  name: string;
  industry: string | null;
  nameMatchMode: NameMatchMode;
  active: boolean;
  createdAt: string;
}
