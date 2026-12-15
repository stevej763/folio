# PR images

Only for images that a pull request needs to show. Generated screenshots (`docs/design/screens/`,
`docs/design/emails/`) are gitignored: copy the few that help a reviewer into `<branch-topic>/` here,
commit them, and embed them in the PR description by commit SHA, so the links keep working after the
branch is deleted:

    https://raw.githubusercontent.com/stevej763/folio/<sha>/docs/pr-images/<branch-topic>/<name>.png
