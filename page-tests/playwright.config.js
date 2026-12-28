import { defineConfig } from '@playwright/test';

/** The page in a real browser, with a bank that each test makes misbehave at will. It needs neither the service nor Docker. */
export default defineConfig({ reporter: 'list', use: { baseURL: 'http://bank.test', locale: 'en-GB' } });
