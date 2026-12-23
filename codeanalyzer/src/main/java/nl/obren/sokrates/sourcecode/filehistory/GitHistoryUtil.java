/*
 * Copyright (c) 2020 Željko Obrenović. All rights reserved.
 */

package nl.obren.sokrates.sourcecode.filehistory;

import nl.obren.sokrates.sourcecode.analysis.FileHistoryAnalysisConfig;
import nl.obren.sokrates.sourcecode.githistory.FileUpdate;
import nl.obren.sokrates.sourcecode.githistory.GitHistoryUtils;

import java.io.File;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public class GitHistoryUtil {
    List<FileModificationHistory> files = new ArrayList<>();
    Map<String, FileModificationHistory> map = new HashMap<>();
    // One id String per commit, shared by the CommitInfo of every file the commit touched.
    private Map<String, String> commitInfoIds = new HashMap<>();

    public List<FileModificationHistory> importGitLsFilesExport(File file, FileHistoryAnalysisConfig config) {
        files = new ArrayList<>();
        map = new HashMap<>();
        commitInfoIds = new HashMap<>();
        GitHistoryUtils.getHistoryFromFile(file, config).forEach(fileUpdate -> {
            processUpdate(fileUpdate);
        });
        return files;
    }

    private void processUpdate(FileUpdate fileUpdate) {
        String path = fileUpdate.getPath();
        FileModificationHistory fileInfo = map.get(path);
        if (fileInfo == null) {
            fileInfo = new FileModificationHistory(path);
            files.add(fileInfo);
            map.put(path, fileInfo);
        }

        CommitInfo commitInfo = new CommitInfo(fileUpdate.getCommitId(), fileUpdate.getDate());
        String sharedId = commitInfoIds.putIfAbsent(commitInfo.getId(), commitInfo.getId());
        if (sharedId != null) {
            commitInfo.setId(sharedId);
        }
        String authorEmail = fileUpdate.getAuthorEmail();
        commitInfo.setEmail(authorEmail);
        commitInfo.setLinesAdded(fileUpdate.getLinesAdded());
        commitInfo.setLinesDeleted(fileUpdate.getLinesDeleted());
        fileInfo.getCommits().add(commitInfo);

        fileInfo.addDateIfAbsent(fileUpdate.getDate());
        fileInfo.addChurn(fileUpdate.getDate(), fileUpdate.getLinesAdded(), fileUpdate.getLinesDeleted());
    }
}
