import OrganizationPageContent from './organization-page-content'
import {getOwnerDetails, searchProjects} from "@/app/api";
import {OwnerOrganization, ScmProvider} from "@/app/types";

type MetadataParamsProps = {
    login: string;
};

type SearchParamsProps = {
    provider?: ScmProvider;
};

export async function generateMetadata(
    {params, searchParams}: { params: MetadataParamsProps, searchParams: SearchParamsProps }
) {
    const org = await getOwnerDetails<OwnerOrganization>(params.login, searchParams.provider);

    const title = org?.name || params.login;
    const description = org?.description || '';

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
    const [organization, projects] = await Promise.all([
        getOwnerDetails<OwnerOrganization>(params.login, searchParams.provider),
        searchProjects({owner: params.login, page: 1}),
    ]);

    return (
        <OrganizationPageContent
            initialOrganization={organization}
            initialProjects={projects}
        />
    );
}
