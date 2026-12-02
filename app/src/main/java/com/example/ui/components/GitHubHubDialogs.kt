package com.example.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.example.data.model.GitHubMergeMethod
import com.example.data.model.GitHubPullRequest

@Composable
fun AddGitHubAccountDialog(
    onDismiss: () -> Unit,
    onAdd: (token: String, label: String) -> Unit
) {
    var label by remember { mutableStateOf("") }
    var token by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Add GitHub Account") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    "Enter a GitHub Personal Access Token (classic with repo, workflow, gist scopes or fine-grained token). Your account will be verified via GitHub API.",
                    style = MaterialTheme.typography.bodySmall
                )
                OutlinedTextField(
                    value = label,
                    onValueChange = { label = it },
                    label = { Text("Account Label (optional)") },
                    placeholder = { Text("Personal, Work, OSS...") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("gh_account_label_input")
                )
                OutlinedTextField(
                    value = token,
                    onValueChange = { token = it },
                    label = { Text("GitHub Personal Access Token") },
                    placeholder = { Text("ghp_... or github_pat_...") },
                    visualTransformation = PasswordVisualTransformation(),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("gh_account_token_input")
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { if (token.isNotBlank()) onAdd(token.trim(), label.trim()) },
                enabled = token.isNotBlank(),
                modifier = Modifier.testTag("gh_account_verify_btn")
            ) { Text("Verify & Add") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@Composable
fun CreateGitHubRepoDialog(
    defaultName: String,
    onDismiss: () -> Unit,
    onCreate: (name: String, description: String, isPrivate: Boolean, linkAndPush: Boolean) -> Unit
) {
    var name by remember { mutableStateOf(defaultName.replace(" ", "-").lowercase()) }
    var description by remember { mutableStateOf("") }
    var isPrivate by remember { mutableStateOf(false) }
    var linkAndPush by remember { mutableStateOf(true) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Create GitHub Repository") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Repository Name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("gh_new_repo_name_input")
                )
                OutlinedTextField(
                    value = description,
                    onValueChange = { description = it },
                    label = { Text("Description (optional)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(
                    modifier = Modifier.fillMaxWidth().clickable { isPrivate = !isPrivate },
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("Private repository", style = MaterialTheme.typography.bodyMedium)
                    Switch(checked = isPrivate, onCheckedChange = { isPrivate = it })
                }
                Row(
                    modifier = Modifier.fillMaxWidth().clickable { linkAndPush = !linkAndPush },
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Checkbox(checked = linkAndPush, onCheckedChange = { linkAndPush = it })
                    Text("Link as origin & push active project", style = MaterialTheme.typography.bodySmall)
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { if (name.isNotBlank()) onCreate(name.trim(), description.trim(), isPrivate, linkAndPush) },
                enabled = name.isNotBlank(),
                modifier = Modifier.testTag("gh_new_repo_confirm_btn")
            ) { Text("Create Repo") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

@Composable
fun CreatePullRequestDialog(
    defaultHead: String,
    defaultBase: String,
    onDismiss: () -> Unit,
    onCreate: (title: String, body: String, head: String, base: String, draft: Boolean) -> Unit
) {
    var title by remember { mutableStateOf("") }
    var body by remember { mutableStateOf("") }
    var head by remember { mutableStateOf(defaultHead) }
    var base by remember { mutableStateOf(defaultBase) }
    var draft by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Open Pull Request") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text("PR Title") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("gh_pr_title_input")
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = head,
                        onValueChange = { head = it },
                        label = { Text("Head (source)") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = base,
                        onValueChange = { base = it },
                        label = { Text("Base (target)") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }
                OutlinedTextField(
                    value = body,
                    onValueChange = { body = it },
                    label = { Text("Description") },
                    minLines = 2,
                    maxLines = 4,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(
                    modifier = Modifier.fillMaxWidth().clickable { draft = !draft },
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Checkbox(checked = draft, onCheckedChange = { draft = it })
                    Text("Create as Draft PR", style = MaterialTheme.typography.bodySmall)
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { if (title.isNotBlank() && head.isNotBlank() && base.isNotBlank()) onCreate(title, body, head, base, draft) },
                enabled = title.isNotBlank() && head.isNotBlank() && base.isNotBlank(),
                modifier = Modifier.testTag("gh_pr_create_confirm_btn")
            ) { Text("Create PR") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

@Composable
fun MergePullRequestDialog(
    pr: GitHubPullRequest,
    onDismiss: () -> Unit,
    onConfirm: (GitHubMergeMethod) -> Unit
) {
    var selected by remember { mutableStateOf(GitHubMergeMethod.MERGE) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Merge PR #${pr.number}") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("${pr.headBranch} -> ${pr.baseBranch}", style = MaterialTheme.typography.bodySmall)
                GitHubMergeMethod.entries.forEach { method ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { selected = method }
                            .padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        RadioButton(selected = selected == method, onClick = { selected = method })
                        Text(method.label, style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }
        },
        confirmButton = {
            Button(onClick = { onConfirm(selected) }) { Text("Confirm Merge") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

@Composable
fun CreateIssueDialog(
    onDismiss: () -> Unit,
    onCreate: (title: String, body: String) -> Unit
) {
    var title by remember { mutableStateOf("") }
    var body by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("New GitHub Issue") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text("Issue Title") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = body,
                    onValueChange = { body = it },
                    label = { Text("Details") },
                    minLines = 3,
                    maxLines = 5,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { if (title.isNotBlank()) onCreate(title, body) },
                enabled = title.isNotBlank()
            ) { Text("Submit Issue") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

@Composable
fun CommentIssueDialog(
    issueNumber: Int,
    onDismiss: () -> Unit,
    onSubmit: (String) -> Unit
) {
    var comment by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Comment on Issue #$issueNumber") },
        text = {
            OutlinedTextField(
                value = comment,
                onValueChange = { comment = it },
                label = { Text("Comment") },
                minLines = 3,
                maxLines = 5,
                modifier = Modifier.fillMaxWidth()
            )
        },
        confirmButton = {
            Button(onClick = { if (comment.isNotBlank()) onSubmit(comment) }, enabled = comment.isNotBlank()) {
                Text("Post")
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

@Composable
fun CreateReleaseDialog(
    onDismiss: () -> Unit,
    onCreate: (tag: String, title: String, notes: String, prerelease: Boolean) -> Unit
) {
    var tag by remember { mutableStateOf("v1.0.0") }
    var title by remember { mutableStateOf("") }
    var notes by remember { mutableStateOf("") }
    var prerelease by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Publish GitHub Release") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = tag,
                    onValueChange = { tag = it },
                    label = { Text("Tag Name (e.g. v1.0.0)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text("Release Title") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = notes,
                    onValueChange = { notes = it },
                    label = { Text("Release Notes (Markdown)") },
                    minLines = 3,
                    maxLines = 5,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(
                    modifier = Modifier.fillMaxWidth().clickable { prerelease = !prerelease },
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Checkbox(checked = prerelease, onCheckedChange = { prerelease = it })
                    Text("Mark as pre-release", style = MaterialTheme.typography.bodySmall)
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { if (tag.isNotBlank()) onCreate(tag, title.ifBlank { tag }, notes, prerelease) },
                enabled = tag.isNotBlank()
            ) { Text("Publish") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

@Composable
fun CreateGistDialog(
    activeFileName: String,
    onDismiss: () -> Unit,
    onCreate: (description: String, isPublic: Boolean) -> Unit
) {
    var description by remember { mutableStateOf("Shared from RonIDE ($activeFileName)") }
    var isPublic by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Publish File as Gist") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("File: $activeFileName", style = MaterialTheme.typography.labelMedium)
                OutlinedTextField(
                    value = description,
                    onValueChange = { description = it },
                    label = { Text("Gist Description") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(
                    modifier = Modifier.fillMaxWidth().clickable { isPublic = !isPublic },
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(if (isPublic) "Public Gist" else "Secret Gist", style = MaterialTheme.typography.bodyMedium)
                    Switch(checked = isPublic, onCheckedChange = { isPublic = it })
                }
            }
        },
        confirmButton = {
            Button(onClick = { onCreate(description, isPublic) }) { Text("Publish Gist") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}
