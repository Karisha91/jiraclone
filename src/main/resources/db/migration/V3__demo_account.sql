-- Marks the shared demo account, its two colleagues and their workspace. See DemoService.
alter table users add column demo boolean not null default false;
alter table workspace add column demo boolean not null default false;
