import { parseBulkUpload, parseCsv } from './bulk-upload-rows';

describe('parseBulkUpload', () => {
  it('reads one question per line and drops empty lines', () => {
    expect(parseBulkUpload('What is a pod?\n\n  Explain DI. \n')).toEqual([
      { body: 'What is a pod?', tags: undefined, notes: undefined },
      { body: 'Explain DI.', tags: undefined, notes: undefined },
    ]);
  });

  it('reads tab-separated topics and notes, and skips a header row', () => {
    expect(parseBulkUpload('Question\tTopics\tNotes\nExplain DI.\tspring, ioc\tAsked at Acme')).toEqual([
      { body: 'Explain DI.', tags: ['spring', 'ioc'], notes: 'Asked at Acme' },
    ]);
  });

  it('keeps a row with notes but no question, for the review list to flag', () => {
    expect(parseBulkUpload('\tjava\tsome note')).toEqual([{ body: '', tags: ['java'], notes: 'some note' }]);
  });

  it('reads CSV files with quoted cells', () => {
    const csv = 'question,topics\r\n"Explain ""DI"", briefly.","spring, ioc"\r\n"Two\nlines",\r\n';
    expect(parseBulkUpload(csv, 'Upload.CSV')).toEqual([
      { body: 'Explain "DI", briefly.', tags: ['spring', 'ioc'], notes: undefined },
      { body: 'Two\nlines', tags: undefined, notes: undefined },
    ]);
  });
});

describe('parseCsv', () => {
  it('keeps a last row without a newline', () => {
    expect(parseCsv('a,b\nc,d')).toEqual([
      ['a', 'b'],
      ['c', 'd'],
    ]);
  });
});
