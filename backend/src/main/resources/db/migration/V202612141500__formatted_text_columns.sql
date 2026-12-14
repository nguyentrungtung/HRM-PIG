-- TASK-062: long notes and descriptions are formatted text (HTML cleaned by HtmlSanitizer), so the
-- columns hold up to 5000 characters of HTML. Widening a varchar keeps every row as it is; rows
-- written before stay plain text and the web view shows them line by line.

alter table emp_contract alter column note type varchar(5000);
alter table ast_asset alter column note type varchar(5000);
alter table wf_request_type alter column description type varchar(5000);
alter table wf_request_value alter column value type varchar(5000);
