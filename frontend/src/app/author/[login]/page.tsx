import AuthorPageContent from './author-page-content'
import {getOwnerDetails, searchProjects} from "@/app/api";
import {OwnerAuthor, ScmProvider} from "@/app/types";

type MetadataParamsProps = {
    login: string;
};

type SearchParamsProps = {
    provider?: ScmProvider;
};

export async function generateMetadata(
    {params, searchParams}: { params: MetadataParamsProps, searchParams: SearchParamsProps }
) {
    const author = await getOwnerDetails<OwnerAuthor>(params.login, searchParams.provider);

    const title = author?.name || params.login;
    const description = author?.description || '';

    return {
        title,
        description,
        openGraph: {
            title,
            description,
        },
        twitter: {
            title,
            description,
        },
    };
}

export default async function Page(
    {params, searchParams}: { params: MetadataParamsProps, searchParams: SearchParamsProps }
) {
    const [author, projects] = await Promise.all([
        getOwnerDetails<OwnerAuthor>(params.login, searchParams.provider),
        searchProjects({owner: params.login, page: 1}),
    ]);

    return (
        <AuthorPageContent
            initialAuthor={author}
            initialProjects={projects}
        />
    );
}
