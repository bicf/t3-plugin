package com.bicf.t3plugin.toolWindow

import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonPrimitive

/**
 * Gives a new T3 draft the Git worktree of its IDE window, so that the thread works in the folder and on the branch of
 * the worktree, as after a selection of the worktree branch in the branch picker of the T3 composer (verified with
 * T3 0.1.9).
 *
 * Rules:
 * - Only the editor tab of a draft (`/draft/<id>`) with the local server, in the IDE window of a linked Git worktree of
 *   the T3 project of the draft (see [com.bicf.t3plugin.project.T3ProjectWindows.projectWorktree]).
 * - Only a draft that T3 saved without a worktree. A draft with another worktree, or a draft that became a thread,
 *   stays as it is.
 * - The script writes `worktreePath` (the window folder), `branch` (the branch of the worktree; null for a detached
 *   `HEAD`) and `envMode: "worktree"` into the saved draft (`t3code:composer-drafts:v1`), then reloads the page: T3
 *   reads its drafts only at a page load. The draft then shows "Current worktree".
 * - T3 writes its pending draft changes at `beforeunload`. The script writes the draft again after that write.
 * - One attempt per draft and per editor tab: a failed write causes no reload loop.
 * - Trade-off: the other T3 pages keep the draft without a worktree in memory, and a later change in such a page can
 *   save it again. The tab keeps the worktree until its next page load, which gives the worktree again.
 * - Trade-off: a draft that the user moved to "Current checkout" gets the worktree again at its next page load.
 */
internal object T3DraftWorktree {

    /** The script for the draft of the path segment [draftId] (`/draft/<draftId>`, as the browser escapes it). */
    fun script(draftId: String, worktreePath: String, branch: String?): String {
        val id = JsonPrimitive(draftId).toString()
        val path = JsonPrimitive(worktreePath).toString()
        val ref = (branch?.let(::JsonPrimitive) ?: JsonNull).toString()
        return """
            (function(){var K='$KEY',p=$path,b=$ref,id;
            try{id=decodeURIComponent($id);}catch(e){return;}
            function apply(){try{var raw=localStorage.getItem(K);if(!raw)return '';
              var v=JSON.parse(raw),s=v&&(v.state||v),d=s&&s.draftThreadsByThreadKey;if(!d||typeof d!=='object')return '';
              for(var key in d){var x=d[key];
                if(!x||!(x.threadId===id||key===id||key.slice(-id.length-1)===':'+id))continue;
                if(x.promotedTo)return '';
                if(x.worktreePath===p&&x.envMode==='worktree')return 'kept';
                if(x.worktreePath)return '';
                x.worktreePath=p;x.branch=b;x.envMode='worktree';localStorage.setItem(K,JSON.stringify(v));return 'written';}
            }catch(e){}return '';}
            if(apply()!=='written')return;
            addEventListener('beforeunload',apply);location.reload();
            })();
        """.trimIndent()
    }

    private const val KEY = "t3code:composer-drafts:v1"
}
